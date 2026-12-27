"""風遁"""
from dsp import *
from nksound import sound
from parts import *  # noqa
from band import chudo, odaiko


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


# ---- 花吹雪: 何百枚もの薄い花びらが擦れ合う。葉擦れの細かい粒と、桜の季節の鈴と琴

def rustle(s, seed, rate=260, lo=950, hi=4800):
    """花びらが擦れる、乾いて柔らかい粒"""
    return grains(s, rate, seed, lo, hi, (.002, .014), (.15, 1.0), 3.0)


@sound('futon.hanafubuki.veil', ja='花びらが身を包む', en='Petals wrap around', dist=36)
def _(k):
    s = 1.7
    rise = whoosh(s, 1500, 320, 2400, .30, 1.1, .4, 1.7, 1.6)
    leaf = rustle(s, 1501) * env(s, (0, 0), (.35, 1), (1.0, .55), (s, 0)) * .9
    x = mix(s, (rise + leaf, 0, 1), (bell(1174.7, 1.2, 1502, .5), .10, .20), (bell(1760, 1.2, 1503, .5), .19, .16), (bell(1568, 1.2, 1504, .6), .30, .16))
    return reverb(drive(x, 1.4), .9, .16)


@sound('futon.hanafubuki.loop', ja='花びらが舞う', en='Petals swirl', loop=True, dist=28, vol=.8)
def _(k):
    s = 3.4
    spin = .60 + .40 * np.sin(2 * np.pi * (5 / (s - .5)) * T(s))
    x = tvf(noise(s, 1510, .4), 380 + 160 * spin, 1300 + 700 * spin, res=5) * spin * 1.7 + rustle(s, 1511, 210) * (.25 + .35 * spin)
    return loop(drive(x, 1.3), .5)


@sound('futon.hanafubuki.launch', ja='花の奔流が放たれる', en='Petals surge forth', dist=44)
def _(k):
    s = 1.5
    x = whoosh(s, 1520, 260, 3400, .14, 1.1, .6, 1.0, 2.0) * 1.4 + thump(s, 330, 90, .05, .13) * .8 + rustle(s, 1521, 420) * env(s, (0, .2), (.12, 1), (.7, .5), (s, 0)) * 1.0
    x = mix(s, (x, 0, 1), (koto(880, .9, 1522), .0, .22), (koto(1174.7, .9, 1523), .045, .22), (koto(1318.5, .9, 1524), .09, .20), (koto(1760, .9, 1525), .135, .18))
    return reverb(drive(x, 1.5), .8, .12)


@sound('futon.hanafubuki.stream', ja='花の川が流れる', en='River of petals rushes', loop=True, dist=36)
def _(k):
    s = 2.4
    w = wobble(s, 7, .35, 1531)
    x = tvf(noise(s, 1530, .3), 520, 2600, res=4) * w * 1.2 + rustle(s, 1532, 420, 1000, 5000) * .7 + lp(noise(s, 1533, 1.2), 320) * .9 * w
    return loop(drive(x, 1.4), .4)


@sound('futon.hanafubuki.cut', ja='花びらが切り裂く', en='Petals cut', var=4, dist=28)
def _(k):
    s = .5
    x = np.zeros(n(s))
    for i in range(4):
        x = mix(s, (x, 0, 1), (tvf(noise(.2, 1540 + 9 * k + i), 2400 + 500 * i, 8200, res=9) * hit(.2, .001, .022), .028 * i + .004 * k, .8), (smack(.2, 1560 + 9 * k + i, 900, 4600, .008), .028 * i + .004 * k, .5))
    return drive(x + thump(s, 460, 180, .02, .035) * .4, 1.5)


@sound('futon.hanafubuki.bloom', ja='花が咲いて弾ける', en='Blossom bursts open', var=3, dist=36)
def _(k):
    s, f = 1.3, (1, 1.122, 1.335)[k]
    x = thump(s, 520 - 30 * k, 150, .03, .07) * .9 + smack(s, 1580 + k, 700, 4200, .012) * .8 + whoosh(s, 1583 + k, 420, 3600, .08, .6, .6, .8, 2.4) * .9 + rustle(s, 1586 + k, 520) * hit(s, .004, .30)
    x = mix(s, (x, 0, 1), (bell(1174.7 * f, 1.1, 1590 + k, .5), .01, .26), (bell(1760 * f, 1.1, 1593 + k, .4), .05, .18))
    return reverb(drive(x, 1.5), .8, .14)


@sound('futon.hanafubuki.scatter', ja='花びらが散る', en='Petals scatter', dist=36)
def _(k):
    s = 2.0
    x = whoosh(s, 1600, 300, 2600, .10, 1.0, .5, .9, 2.2) * .9 + rustle(s, 1601, 480) * env(s, (0, .4), (.06, 1), (.6, .45), (s, 0), curve=1.4) + thump(s, 300, 110, .03, .07) * .5
    return reverb(drive(x, 1.3), .9, .12)


# ---- 大突風: 胸いっぱいに吸い、息ひとつが野分になる

def gale(s, seed, f=360):
    """家を揺らす暴風。息の唸り(200〜900Hz)と、隙間を抜ける笛鳴り"""
    t = T(s)
    gust = wobble(s, 3.2, .45, seed + 5)
    a = f * (1 + .28 * np.sin(2 * np.pi * .9 * t) + .12 * np.sin(2 * np.pi * 2.3 * t + 1))
    x = tvf(noise(s, seed, .5), a * .60, a * 2.4, slope=20, res=5) * gust * 1.5
    pipe = tvf(noise(s, seed + 1, .3), a * 3.1, a * 3.7, slope=34, res=16) * wobble(s, 5, .8, seed + 6) * .55
    air = bp(noise(s, seed + 2), 1900, 7000) * (.10 + .16 * gust)
    low = lp(noise(s, seed + 3, 1.5), 170) * gust * 2.0
    return x + pipe + air + low


@sound('futon.daitoppuu.inhale', ja='大きく息を吸う', en='Deep breath drawn', dist=24)
def _(k):
    s = .55
    t = T(s)
    x = tvf(noise(s, 1700, .2), 500 + 1500 * (t / s) ** 2, 1500 + 3600 * (t / s) ** 2, res=7) * env(s, (0, 0), (.40, 1), (.47, .7), (s, 0), curve=1.5)
    return drive(x + tvf(noise(s, 1701), 260, 760, res=8) * env(s, (0, 0), (.38, 1), (s, 0)) * .7, 1.5)


@sound('futon.daitoppuu.blow', ja='暴風が吹き出す', en='Gale erupts', dist=56)
def _(k):
    s = 1.7
    x = gale(s, 1710, 420) * env(s, (0, 1), (.10, 1), (.6, .6), (s, 0), curve=1.2) + thump(s, 240, 62, .05, .18) * 1.3 + smack(s, 1716, 300, 2600, .03) * 1.2 + whoosh(s, 1717, 240, 3200, .08, 1.1, .5, .8, 2.0) * 1.2
    return reverb(drive(x, 1.9), .9, .12)


@sound('futon.daitoppuu.loop', ja='暴風が吹き荒れる', en='Gale roars', loop=True, dist=48)
def _(k):
    s = 5.0
    x = gale(s, 1720)
    for i in range(6):       # はためく紙と、飛んでいく木の葉
        x = mix(s, (x, 0, 1), (paper(.35, 1730 + i, 240, 4800) * hit(.35, .02, .10), .5 + .62 * i, .35))
    x += grains(s, 60, 1740, 1200, 5200, (.002, .012)) * .22
    return loop(drive(x, 1.6), .7)


@sound('futon.daitoppuu.end', ja='風が吹き抜ける', en='Gale passes', dist=40)
def _(k):
    s = 1.9
    x = gale(s, 1750, 400) * env(s, (0, .8), (.15, 1), (s, 0), curve=1.8)
    return reverb(drive(x, 1.4), 1.1, .18)


@sound('futon.daitoppuu.slam', ja='壁に叩きつけられる', en='Slammed into the wall', var=3, dist=32)
def _(k):
    s = .9
    x = thump(s, 240 + 14 * k, 108, .03, .08) * .85 + smack(s, 1760 + k, 420, 3400, .040) * 3.0 + wood(s, 240 + 30 * k, 1764 + k, .07) * 1.0 + grains(s, 110, 1768 + k, 500, 3600, (.002, .014)) * hit(s, .01, .20) * .8
    return reverb(drive(x, 1.9), .5, .10)


@sound('futon.daitoppuu.kindle', ja='風に煽られ火が燃え広がる', en='Wind fans the flames', dist=40)
def _(k):
    s = 1.5
    t = T(s)
    roar = tvf(noise(s, 1780, .5), 180, 900 + 1500 * np.exp(-t / .3), res=3) * wobble(s, 13, .6, 1781) * env(s, (0, 0), (.12, 1), (s, 0), curve=1.3) * 1.6
    return drive(roar + grains(s, 90, 1782, 1200, 6000, (.001, .006)) * hit(s, .05, .5) * .9 + whoosh(s, 1783, 300, 2600, .14, .8, .4, 1, 2) * .8, 1.7)


# ---- 大扇。骨は黒漆の竹、紙は張りのある地紙。開く時は「ぱららっ」と一折りずつ弾ける

def ribs(s, n, seed, gap=.018, first=.02, base=620):
    """骨と紙が一折りずつ弾けて開く"""
    x = np.zeros(int(s * SR))
    for i in range(n):
        q = i / max(1, n - 1)
        hitv = wood(.10, base * (1 + .5 * q), seed + i, .018) * .8 + smack(.10, seed + 40 + i, 900, 4200, .010) * .9 + paper(.10, seed + 80 + i, 420, 5200) * hit(.10, .002, .03) * .6
        x = mix(s, (x, 0, 1), (hitv, first + gap * i * (1 - .35 * q), .55 + .45 * q))
    return x


@sound('futon.ohougi.scroll', ja='巻物が開く', en='Scroll unrolls', dist=24)
def _(k):
    s = .9
    x = whoosh(s, 1800, 700, 3600, .24, .5, .5, 1.4, 2) * .8 + paper(s, 1801, 300, 4600) * env(s, (0, 0), (.06, 1), (.30, .5), (.5, 0), curve=1.2) * 1.4
    stamp = thump(.4, 260, 120, .03, .06) * .7 + smack(.4, 1804, 500, 3000, .02) * 1.1
    return drive(mix(s, (x, 0, 1), (stamp, .40, 1)), 1.4)


@sound('futon.ohougi.appear', ja='大扇が現れる', en='War fan appears', dist=32)
def _(k):
    s = 1.4
    puff = tvf(noise(s, 1810, .4), 260, 2600 * np.exp(-T(s) / .35) + 700, res=2) * hit(s, .006, .22) * 1.5
    x = puff + thump(s, 230, 110, .04, .10) * .9 + wood(s, 330, 1812, .08) * 1.0 + bell(1240, s, 1813, .5) * hit(s, .002, .5) * .10
    return reverb(drive(x, 1.5), .9, .16)


@sound('futon.ohougi.open', ja='大扇を開く', en='War fan snaps open', dist=32)
def _(k):
    s = .9
    x = ribs(s, 11, 1820, .020) * 1.3 + whoosh(s, 1822, 420, 2800, .20, .5, .5, 1.2, 2.2) * .7
    last = smack(.4, 1824, 500, 3800, .03) * 1.4 + wood(.4, 420, 1825, .06)
    return reverb(drive(mix(s, (x, 0, 1), (last, .20, 1.1)), 1.7), .5, .10)


@sound('futon.ohougi.snap', ja='扇の骨が鳴る', en='Fan ribs click', var=3, dist=24)
def _(k):
    s = .45
    return drive(ribs(s, 5 + k, 1840 + 10 * k, .017, .006, 680 + 40 * k) * 1.3 + whoosh(s, 1846 + k, 700, 2600, .10, .4, .4) * .35, 1.5)


@sound('futon.ohougi.fold', ja='大扇を閉じる', en='War fan folds', dist=24)
def _(k):
    s = .9
    x = ribs(s, 9, 1850, .016, .01, 900)[::-1].copy()
    x = np.concatenate([x[int(.55 * SR):], np.zeros(int(.55 * SR))])[:int(s * SR)]
    end = wood(.5, 460, 1853, .07) * 1.3 + smack(.5, 1854, 500, 3200, .014) * 1.2
    puff = tvf(noise(.7, 1855, .4), 300, 1500, res=2) * hit(.7, .02, .16) * .7
    return drive(mix(s, (x, 0, .9), (end, .30, 1), (puff, .33, 1)), 1.5)


@sound('futon.ohougi.swing', ja='大扇を振る', en='War fan swings', var=3, dist=32)
def _(k):
    s = .8
    big = whoosh(s, 1860 + 10 * k, 240, 1700, .24, 1.0, .3, 1.5, 1.8) * 1.3
    flap = tvf(noise(s, 1864 + k, .4), 500, 2400, res=3) * hit(s, .10, .10) * (.6 + .4 * np.sin(2 * np.pi * (46 + 4 * k) * T(s))) * .9
    return drive(big + flap + ribs(s, 4, 1866 + 10 * k, .022, .03) * .5, 1.5)


@sound('futon.ohougi.nagi', ja='薙ぐ風が走る', en='Sweeping gale', var=3, dist=48)
def _(k):
    s = 1.2
    front = whoosh(s, 1890 + 10 * k, 380, 3200, .10, 1.0, .6, .8, 1.9) * 1.5
    t = T(s)
    pleat = tvf(noise(s, 1893 + k, .3), 700, 3000 * np.exp(-t / .5) + 700, res=5) * hit(s, .02, .34) * (.55 + .45 * np.sin(2 * np.pi * (30 - 9 * t) * t))
    return reverb(drive(front + pleat * 1.2 + thump(s, 250, 100, .05, .09) * .7, 1.7), .7, .12)


@sound('futon.ohougi.cut', ja='風に斬られる', en='Wind cuts', var=3, dist=24)
def _(k):
    s = .4
    x = whoosh(s, 1920 + k, 1300, 5200, .06, .3, .8, .8, 2.4) * .8 + smack(s, 1925 + k, 600, 4600, .016) * 1.5 + paper(s, 1928 + k, 380, 5400) * hit(s, .003, .05) * .8
    return drive(x, 1.5)


@sound('futon.ohougi.whirl', ja='扇が風を巻き取る', en='Fan winds up the air', dist=32)
def _(k):
    s = 1.0
    t = T(s)
    x = tvf(noise(s, 1940, .4), 260 + 260 * t, 700 + 2400 * t, res=4) * env(s, (0, 0), (.12, .6), (.40, 1), (.62, 0), curve=1.3) * (.5 + .5 * np.sin(2 * np.pi * (4 + 9 * t) * t))
    return drive(x * 1.8 + whoosh(s, 1942, 420, 2600, .36, .6, .5, 2, 2) * .8, 1.5)


@sound('futon.ohougi.ren', ja='竜巻を突き放つ', en='Tornado thrusts forth', dist=56)
def _(k):
    s = 1.6
    x = hp(howl(s, 1950, 620, 260, 2.2), 210) * env(s, (0, 0), (.04, 1), (.6, .7), (s, 0), curve=1.3) * 1.5 + whoosh(s, 1956, 420, 3600, .07, .9, .7, .7, 2) * 1.8 + thump(s, 250, 120, .05, .09) * .5 + smack(s, 1958, 400, 3200, .03) * 1.6
    return reverb(drive(x, 1.8), .9, .12)


@sound('futon.ohougi.ren_loop', ja='竜巻が掘り進む', en='Tornado drills', loop=True, dist=48, vol=.9)
def _(k):
    s = 4.0
    t = T(s)
    drill = tvf(noise(s, 1970, .3), 620 + 180 * np.sin(2 * np.pi * 1.5 * t), 2600 + 700 * np.sin(2 * np.pi * 1.5 * t + 1), res=5) * (.55 + .45 * np.sin(2 * np.pi * 9 * t)) * 1.3
    x = howl(s, 1974, 480, 200, 1.0) * .8 + drill + grains(s, 120, 1979, 700, 4200, (.002, .012)) * .3
    return loop(drive(x, 1.6), .6)


@sound('futon.ohougi.burst', ja='竜巻が弾ける', en='Tornado bursts', dist=56)
def _(k):
    s = 1.6
    x = thump(s, 230, 76, .05, .14) * 1.0 + smack(s, 1990, 360, 3600, .04) * 2.0 + whoosh(s, 1991, 300, 3600, .06, 1.1, .6, .6, 2) * 1.5 + ribs(s, 14, 1992, .012, .01) * .8 + grains(s, 70, 1994, 700, 3800, (.002, .014)) * hit(s, .02, .35) * .8
    return reverb(drive(x, 1.8), 1.0, .14)


@sound('futon.ohougi.leap', ja='扇で跳び上がる', en='Leaps with the fan', dist=32)
def _(k):
    s = .8
    return drive(whoosh(s, 2000, 300, 2600, .18, .8, .5, 1.0, 1.8) * 1.3 + smack(s, 2002, 300, 2200, .02) * .9 + grains(s, 70, 2003, 600, 3000, (.002, .012)) * hit(s, .01, .14) * .6, 1.4)


@sound('futon.ohougi.sky', ja='天に大扇が開く', en='A vast fan opens in the sky', dist=64)
def _(k):
    s = 1.0
    t = T(s)
    x = ribs(s, 14, 2010, .024, .01, 420) * 1.5 + tvf(noise(s, 2012, .5), 220 + 200 * t, 700 + 2200 * t, res=3) * env(s, (0, 0), (.62, 1), (.76, 0), curve=1.8) * 1.6
    for i, f in enumerate((587.3, 698.5, 880.0)):       # 月が満ちる
        x = mix(s, (x, 0, 1), (bell(f, .7, 2014 + i, .4), .06 + .17 * i, .13))
    return reverb(drive(x, 1.5), .8, .14)


@sound('futon.ohougi.oroshi', ja='空から風が叩き落とされる', en='The sky slams down', dist=72)
def _(k):
    s = 2.6
    t = T(s)
    slam = thump(s, 170, 52, .07, .24) * 1.5 + smack(s, 2020, 260, 3200, .05) * 2.6 + smack(s, 2021, 700, 4600, .02) * 1.4
    rush = gale(s, 2022, 380) * env(s, (0, 1), (.25, .8), (s, 0), curve=1.7) * 1.1
    earth = grains(s, 90, 2030, 400, 3000, (.003, .02)) * hit(s, .03, .55) * 1.1
    cold = tvf(noise(s, 2033, .2), 1800, 6000 * np.exp(-t / .8) + 1500, res=3) * hit(s, .05, .6) * .5
    return reverb(drive(slam + rush + earth + cold, 2.1), 1.5, .16)


@sound('futon.ohougi.aori', ja='足元を煽って舞い上がる', en='Fans the ground and soars', dist=48)
def _(k):
    s = 1.2
    x = whoosh(s, 2040, 300, 3000, .10, 1.0, .5, .8, 1.8) * 1.5 + thump(s, 240, 120, .05, .09) * .5 + smack(s, 2042, 360, 2800, .03) * 1.5 + hp(howl(s, 2043, 620, 200, 1.6), 210) * env(s, (0, 0), (.15, .7), (s, 0), curve=1.4) * .7
    return reverb(drive(x, 1.6), .7, .12)


@sound('futon.ohougi.guard', ja='扇が受け流す', en='Fan deflects', var=3, dist=32)
def _(k):
    s = .6
    x = smack(s, 2060 + k, 500, 3800, .022) * 1.6 + wood(s, 380 + 30 * k, 2064 + k, .06) * 1.1 + whoosh(s, 2067 + k, 500, 3400, .08, .6, .6, .8, 2.2) * 1.0 + thump(s, 240, 130, .03, .05) * .6
    return reverb(drive(x, 1.6), .4, .10)


# ---- 千本風車: 縁日の風車。紙と竹の軽い音が、千本ぶん重なって怖くなる

def karakara(s, seed, rate, even=.12, tone=1.0):
    """風車の串が竹を叩く、からからという音"""
    r = rng(seed)
    x, at, i = np.zeros(n(s)), .02, 0
    while at < s - .12:
        k = 1 + .10 * ((i * 7) % 4) / 3
        q = wood(.10, 1050 * tone * k, seed + i % 6, .012) * .9 + wood(.10, 640 * tone * k, seed + 9 + i % 5, .016) * .55 + paper(.10, seed + 20 + i % 7, 700, 4200) * hit(.10, .004, .02) * .5
        x = mix(s, (x, 0, 1), (q, at, .6 + .4 * r.random()))
        at += (1 / rate) * (1 + even * (r.random() - .5) * 2)
        i += 1
    return x


@sound('futon.rasen_kazaguruma.ibuki', ja='風車に息を吹く', en='A breath on a pinwheel', dist=20)
def _(k):
    s = 1.5
    t = T(s)
    suu = tvf(noise(s, 2100, .2), 600 + 1500 * np.minimum(1, t / .4), 1500 + 2600 * np.minimum(1, t / .4), res=7) * env(s, (0, 0), (.16, .25), (.38, .7), (.44, 0), (s, 0)) * .8
    fuu = tvf(noise(s, 2102, .2), 700 - 160 * t, 2600 - 900 * t, res=8) * env(s, (0, 0), (.48, 0), (.54, 1), (.80, .55), (1.1, 0), (s, 0))
    kara = karakara(.85, 2104, 15) * env(.85, (0, .2), (.4, 1), (.85, .5))
    return reverb(drive(mix(s, (suu + fuu, 0, 1), (kara, .62, .55)), 1.4), .8, .14)


@sound('futon.rasen_kazaguruma.karakara', ja='風車がからからと回る', en='Pinwheels rattle', loop=True, dist=32, vol=.7)
def _(k):
    s = 3.4
    x = sum(karakara(s, 2110 + 31 * i, 11 + 2.3 * i, .2, .8 + .16 * i) * (.8 - .1 * i) for i in range(5))
    air = tvf(noise(s, 2118, .4), 420, 1900, res=4) * wobble(s, 3, .4, 2119) * .5
    return loop(drive(x * .7 + air, 1.4), .5)


@sound('futon.rasen_kazaguruma.mebuki', ja='千の風車が芽吹く', en='A thousand pinwheels sprout', dist=48)
def _(k):
    s = 2.4
    r = rng(2130)
    x = whoosh(s, 2131, 340, 2600, .5, 1.3, .5, 1.6, 1.6) * .8 + smack(s, 2129, 420, 3000, .02) * 1.4 + wood(s, 420, 2128, .05)
    for i in range(46):       # 竹の子が抜ける、ぽぽぽという音が遠ざかる
        q = i / 45
        at = .04 + 1.55 * q ** .85 + .02 * r.random()
        f = 330 + 420 * q + 120 * r.random()
        pon = sine(glide(.16, f * .72, f, .02)) * hit(.16, .002, .035) + wood(.16, f * 1.9, 2140 + i % 9, .02) * .6 + paper(.16, 2150 + i % 8, 700, 4600) * hit(.16, .004, .03) * .5
        x = mix(s, (x, 0, 1), (pon, at, .75 * (1 - .55 * q)))
    for i, f in enumerate((587.3, 698.5, 880, 1046.5, 1174.7)):
        x = mix(s, (x, 0, 1), (koto(f, 1.0, 2160 + i), .08 + .24 * i, .26 - .03 * i))
    return reverb(drive(x, 1.5), 1.0, .15)


@sound('futon.rasen_kazaguruma.take', ja='大竹が地を割る', en='Giant bamboo bursts forth', dist=64)
def _(k):
    s = 2.0
    t = T(s)
    crack = sum(mix(s, (wood(.3, 210 + 45 * i, 2170 + i, .05) * 1.2 + smack(.3, 2176 + i, 400, 3600, .02), .05 * i + .012 * (i % 2), 1 - .1 * i)) for i in range(6))
    creak = tvf(noise(s, 2184, .4), 260 + 420 * t, 760 + 900 * t, slope=30, res=13) * env(s, (0, 0), (.1, 1), (.5, .5), (.9, 0), (s, 0)) * (.5 + .5 * np.sin(2 * np.pi * (22 + 16 * t) * t))
    earth = thump(s, 230, 62, .05, .20) * 1.3 + grains(s, 90, 2188, 260, 2600, (.003, .02)) * hit(s, .02, .4) * .9
    return reverb(drive(crack + creak * .9 + earth + whoosh(s, 2189, 260, 2200, .2, .9, .4, 1, 2) * .8, 1.8), .9, .12)


@sound('futon.rasen_kazaguruma.hiraku', ja='大風車の羽根が開く', en='A great vane unfurls', dist=72)
def _(k):
    s = 1.6
    drum = hp(np.pad(odaiko(0), (0, n(s)))[:n(s)], 190, 3) * .9 + hp(np.pad(chudo(1), (0, n(s)))[:n(s)], 170) * .6
    cloth = tvf(noise(s, 2200, .3), 320, 3200 * np.exp(-T(s) / .3) + 800, slope=18, res=4) * hit(s, .012, .16) * 1.4
    pap = paper(s, 2202, 260, 4800) * env(s, (0, 0), (.02, 1), (.20, .5), (.42, 0), (s, 0)) * 1.3
    return reverb(drive(drum * 1.0 + cloth * 1.7 + pap * 1.5 + smack(s, 2206, 420, 3600, .03) * 2 + wood(s, 260, 2204, .07) * .8, 1.7), 1.1, .16)


@sound('futon.rasen_kazaguruma.unari', ja='大風車が唸る', en='The great pinwheel hums', loop=True, dist=80)
def _(k):
    s = 4.6
    t = T(s)
    beat = .55 + .45 * np.sin(2 * np.pi * (11 / (s - .6)) * t)
    x = tvf(noise(s, 2210, .5), 230 + 120 * beat, 700 + 500 * beat, slope=22, res=7) * beat * 1.7 + tvf(noise(s, 2212, .3), 1500, 3800, res=4) * beat ** 2 * .28
    fue = sum(sine(f + 3 * np.sin(2 * np.pi * 4.8 * t + i)) * a for i, (f, a) in enumerate(((587.3, .10), (880, .06), (1174.7, .03)))) * wobble(s, 1.3, .7, 2214)
    return loop(drive(x + fue * .8 + lp(noise(s, 2216, 1.4), 170) * beat * 1.6, 1.5), .6)


@sound('futon.rasen_kazaguruma.tome', ja='風車が止まる', en='The pinwheel stops', dist=24)
def _(k):
    s = .9
    x = wood(s, 900, 2220, .03) * 1.2 + smack(s, 2221, 900, 5200, .006) * 1.1 + paper(s, 2222, 600, 5200) * hit(s, .002, .03) * .9
    return reverb(drive(mix(s, (x, 0, 1), (bell(1174.7, .8, 2223, .5), .0, .20)), 1.4), .9, .10)


@sound('futon.rasen_kazaguruma.hanatsu', ja='溜まった風が逆さに爆ぜる', en='Pent-up wind bursts backward', dist=96)
def _(k):
    s = 3.4
    t = T(s)
    boom = thump(s, 250, 56, .06, .26) * 1.5 + smack(s, 2230, 240, 3200, .05) * 2.2
    wind = gale(s, 2232, 460) * env(s, (0, 1), (.12, 1), (.9, .5), (s, 0), curve=1.3) * 1.2 + whoosh(s, 2238, 300, 4200, .08, 1.6, .6, .6, 1.9) * 1.6
    tear = sum(mix(s, (paper(.5, 2240 + i, 300, 5600) * hit(.5, .006, .11) + tvf(noise(.5, 2250 + i), 900, 6000 - 500 * i, res=6) * hit(.5, .003, .07) * .8, .02 + .075 * i, 1 - .09 * i)) for i in range(8))
    ko = np.pad(odaiko(1), (0, n(s)))[:n(s)]
    leaf = grains(s, 300, 2262, 900, 5200, (.002, .014), (.15, 1), 3) * env(s, (0, 0), (.3, 1), (1.4, .5), (s, 0)) * .7
    return reverb(drive(boom + wind + tear * 1.2 + ko * .9 + leaf, 1.9), 1.4, .13)


@sound('futon.rasen_kazaguruma.nagori', ja='風車がひとつ回っている', en='One pinwheel still turns', loop=True, dist=20, vol=.8)
def _(k):
    s = 4.2
    x = karakara(s, 2270, 5.5, .35) * wobble(s, 1.1, .5, 2271) + grains(s, 40, 2272, 1100, 4600, (.002, .012), (.1, .8), 3) * .22 + tvf(noise(s, 2274, .4), 360, 1300, res=4) * wobble(s, 1.6, .5, 2275) * .35
    return loop(drive(x, 1.3), .6)


# ---- 天昇大竜巻: 空が一匹の生き物として唸る。太い息(200-900Hz)、裂ける笛、法螺貝の遠鳴り

def horagai(s, seed, f=196, at=.15):
    """法螺貝。息を張り上げて、音程がしゃくり上がる"""
    t = T(s)
    p = f * (1 + .16 * np.clip((t - at) / .35, 0, 1)) * (1 + .006 * np.sin(2 * np.pi * 5.1 * t))
    x = sum(sine(p * k) * a for k, a in ((1, .5), (2, 1), (3, .8), (4, .55), (5, .34), (6, .2), (8, .1)))
    return drive(x * .4, 1.6) + tvf(noise(s, seed, .3), 500, 2600, res=5) * .10


@sound('futon.tenshou_tatsumaki.yobi', ja='空を掴んで引く', en='The sky is seized', dist=40)
def _(k):
    s = 2.2
    grab = whoosh(s, 2300, 280, 2600, .16, .7, .4, 1, 2) * 1.2 + smack(s, 2301, 300, 2600, .03) * .9 + np.pad(odaiko(2), (0, n(s)))[:n(s)] * .5
    rope = tvf(noise(s, 2302, .4), 240 + 160 * T(s), 720 + 380 * T(s), slope=30, res=13) * env(s, (0, 0), (.3, 0), (.6, .7), (1.7, 1), (s, 0)) * (.5 + .5 * np.sin(2 * np.pi * (15 + 5 * T(s)) * T(s)))
    return reverb(drive(grab + rope * .9, 1.6), .9, .13)


@sound('futon.tenshou_tatsumaki.oriru', ja='雲の天井が降りてくる', en='The cloud ceiling descends', dist=128)
def _(k):
    s = 2.6
    t = T(s)
    a = 620 - 260 * (t / s)
    moan = tvf(noise(s, 2310, .5), a * .7, a * 1.35, slope=30, res=13) * 1.3 + tvf(noise(s, 2311, .3), a * 1.7, a * 2.2, slope=30, res=12) * .5
    e = env(s, (0, 0), (.5, .6), (1.3, .75), (1.62, 1), (1.72, .0), (s, 0), curve=1.2)
    conch = horagai(s, 2313, 174.6, .4) * env(s, (0, 0), (.25, .8), (1.3, 1), (1.64, .6), (1.72, 0), (s, 0))
    return reverb(drive((moan + lp(noise(s, 2314, 1.4), 170) * 1.8) * e + conch * .55, 1.6), 1.2, .16)


@sound('futon.tenshou_tatsumaki.fureru', ja='天と地が触れる', en='Heaven touches earth', dist=160)
def _(k):
    s = 3.6
    boom = thump(s, 260, 52, .06, .30) * 1.5 + smack(s, 2320, 240, 3000, .06) * 2.4 + np.pad(odaiko(0), (0, n(s)))[:n(s)] * .8
    wind = hp(howl(s, 2322, 460, 220, 1.6), 150) * env(s, (0, .2), (.18, 1), (1.4, .7), (s, 0), curve=1.2) * 1.5 + gale(s, 2326, 520) * env(s, (0, 0), (.12, 1), (1.0, .6), (s, 0)) * 1.0
    rock = grains(s, 120, 2332, 300, 3000, (.003, .024)) * env(s, (0, .4), (.1, 1), (1.6, .3), (s, 0)) * 1.0
    crash_ = sum(mix(s, (wood(.4, 190 + 60 * i, 2334 + i, .06) + smack(.4, 2340 + i, 420, 3400, .02), .10 + .13 * i, .9 - .1 * i)) for i in range(6))
    return reverb(drive(boom + wind + rock + crash_, 1.9), 1.5, .13)


@sound('futon.tenshou_tatsumaki.loop', ja='大竜巻が唸る', en='The great tornado roars', loop=True, dist=128)
def _(k):
    s = 5.4
    t = T(s)
    turn = .58 + .42 * np.sin(2 * np.pi * (7 / (s - .7)) * t)
    x = hp(howl(s, 2350, 330, 150, .55), 120) * 1.0 + tvf(noise(s, 2354, .5), 260, 900 + 700 * turn, res=4) * turn * 1.6 + tvf(noise(s, 2356, .3), 1900, 5200, res=4) * turn ** 2 * .34
    for i in range(7):       # 瓦と丸太がぶつかる
        x = mix(s, (x, 0, 1), (wood(.4, 240 + 90 * (i * 3 % 5), 2360 + i, .05) * .8 + smack(.4, 2370 + i, 500, 3800, .012) * .7, .3 + .66 * i, .30 + .10 * (i % 3)))
    return loop(drive(x + grains(s, 60, 2380, 500, 3600, (.002, .016)) * .3, 1.6), .7)


@sound('futon.tenshou_tatsumaki.rai', ja='雲の中で雷が鳴る', en='Thunder inside the funnel', var=3, dist=96)
def _(k):
    s = 1.7
    t = T(s)
    crack = tvf(noise(s, 2390 + 7 * k), 900, 6500 * np.exp(-t / .12) + 700, res=3) * hit(s, .001, .07) * 1.3
    roll = tvf(noise(s, 2391 + 7 * k, .8), 130, 700, res=3) * env(s, (0, .3), (.06, 1), (.35, .5), (.6, .75), (s, 0), curve=1.3) * wobble(s, 9, .7, 2392 + 7 * k) * 2.2
    return reverb(drive(crack + roll, 1.8), 1.3, .18)


@sound('futon.tenshou_tatsumaki.kuzure', ja='竜巻が根元から崩れる', en='The tornado breaks from its root', dist=128)
def _(k):
    s = 4.4
    t = T(s)
    fall = howl(s, 2410, 420, 160, .8) * env(s, (0, 1), (.6, .8), (2.2, .35), (s, 0), curve=1.2) * 1.2
    sigh = tvf(noise(s, 2414, .4), 900 * np.exp(-t / 1.6) + 220, 2600 * np.exp(-t / 1.4) + 500, res=6) * env(s, (0, .3), (.5, 1), (s, 0), curve=1.4)
    x = fall + sigh + smack(s, 2416, 260, 2600, .05) * 1.4
    r = rng(2418)
    for i in range(26):      # 瓦・丸太・土くれが、間を置いて次々に落ちてくる
        at = .7 + 2.9 * (i / 26) ** .8 + .1 * r.random()
        f = 150 + 330 * r.random()
        hitv = thump(.5, f * 1.6, f * .7, .02, .06) * .9 + smack(.5, 2420 + i, 380, 3600, .02) * 1.1 + (wood(.5, f * 2, 2450 + i, .05) if i % 2 else grains(.5, 120, 2480 + i, 600, 4200, (.002, .01)) * hit(.5, .002, .09)) * .9
        x = mix(s, (x, 0, 1), (hitv, at, .85 - .45 * i / 26))
    return reverb(drive(x, 1.7), 1.3, .13)


# ---- 真空圏: 音の無い場所。細く、内へ、尽きる。破れ目は乾いて短く、最後に鈴が一つ

@sound('futon.shinkuuken.shimeru', ja='空気を握り締める', en='The air is clenched', dist=32)
def _(k):
    s = 2.8
    x = np.zeros(n(s))
    for i, at in enumerate((.0, 1.05, 1.5, 1.95)):   # 開く → 三度の締め
        g = whoosh(.5, 2500 + i, 420 + 90 * i, 1900 + 500 * i, .10, .5, .4, 1, 2) * (.7 + .15 * i) + smack(.5, 2510 + i, 420, 2400, .02) * (.0 if i == 0 else .55)
        cr = tvf(noise(.5, 2520 + i, .4), 380 + 120 * i, 900 + 260 * i, slope=30, res=12) * env(.5, (0, 0), (.05, 1), (.42, .5), (.5, 0)) * .5
        x = mix(s, (x, 0, 1), (g + cr, at, 1))
    return reverb(drive(x, 1.5), .5, .08)


@sound('futon.shinkuuken.suu', ja='音ごと吸われていく', en='Even sound is drawn in', dist=64)
def _(k):
    s = 2.28
    t = T(s)
    up = (t / s) ** 1.7
    air_ = tvf(noise(s, 2530, .3), 260 + 900 * up, 1100 + 3400 * up, slope=26, res=8) * (.25 + .75 * up)
    whine = tvf(noise(s, 2531, .5), 520 + 1500 * up, 620 + 1750 * up, slope=36, res=15) * (.2 + .6 * up)
    puls = 1 + .55 * sum(np.exp(-((t - a) / .06) ** 2) for a in (1.05, 1.5, 1.95))
    # 息がぷつりと切れて、余韻を残さない
    e = env(s, (0, 0), (.12, .5), (1.8, 1), (2.16, .8), (2.21, 0), (s, 0), curve=1.2)
    return drive((air_ + whine) * puls * e, 1.6)


@sound('futon.shinkuuken.hajike', ja='真空が破れる', en='The vacuum bursts', dist=128)
def _(k):
    s = 2.6
    t = T(s)
    crack = smack(s, 2540, 520, 5200, .018) * 3.0 + hp(thump(s, 620, 230, .03, .09), 200) * 1.2
    skin = hp(np.pad(chudo(0), (0, n(s)))[:n(s)], 210, 3) * .7
    rush = tvf(noise(s, 2543, .3), 380 + 1500 * np.exp(-t / .25), 1300 + 4200 * np.exp(-t / .3), res=5) * env(s, (0, 0), (.03, 1), (.5, .5), (1.4, .16), (s, 0), curve=1.5) * 1.3
    back = hp(howl(s, 2545, 520, 260, .9), 230, 3) * env(s, (0, 0), (.35, .0), (.8, .6), (s, 0)) * .7      # 空気が戻ってくる
    leaf = grains(s, 90, 2549, 1500, 6000, (.002, .010)) * env(s, (0, 0), (.4, .3), (1.0, .5), (s, 0)) * .35
    return reverb(drive(crack + skin + rush + back + leaf, 1.9), .8, .12)


@sound('futon.shinkuuken.suzu', ja='いまさら、鈴が鳴る', en='A small bell rings, too late', dist=24)
def _(k):
    s = 2.4
    def rin_(f, seed): return modes(1.8, f * np.array([1, 1.008, 1.98, 2.76, 4.1]), [.55, .5, .28, .18, .09], [1, .7, .5, .34, .2], seed)
    x = mix(s, (rin_(1650, 2560), 0, 1), (rin_(1650, 2561), .16, .42), (rin_(1650, 2562), .27, .25))
    ball = grains(s, 30, 2563, 2600, 6000, (.001, .004)) * env(s, (0, 1), (.35, .2), (.5, 0), (s, 0)) * .12
    return reverb(x * .7 + ball, 1.4, .20)


# ---- 凪・一太刀: 静けさが主役。止む・鼓動・草を踏まない足・抜く・鍔・ずれる・落ちる・帰る

@sound('futon.nagi.yamu', ja='風が止んでいく', en='The wind dies away', dist=48)
def _(k):
    s = 3.2
    t = T(s)
    q = np.clip(1 - t / 2.5, 0, 1)
    grass = grains(s, 330 * q ** 1.4 + 3, 2600, 1400, 6200, (.002, .011)) * (.25 + .75 * q) * .55
    air = tvf(noise(s, 2601, .5), 240 + 380 * q, 620 + 1900 * q ** 1.3, slope=22, res=7) * q ** 1.2 * 1.3
    rain = grains(s, 190 * q ** 2 + 1, 2602, 2400, 7600, (.0008, .003)) * .30 * q
    # 風が落ちきる所で、耳鳴りのように細い一音だけが残る
    rin = modes(s, 620 * np.array([1, 1.004, 2.72, 5.1]), [1.3, 1.2, .6, .3], [1, .8, .28, .10], 2603) * env(s, (0, 1), (.9, .8), (1.6, 0), (s, 0))
    x = mix(s, ((grass + air + rain) * env(s, (0, 0), (.25, 1), (2.6, .8), (s, 0)), 0, 1), (rin * .22, 1.55, 1))
    return reverb(drive(x, 1.4), 1.1, .14)


@sound('futon.nagi.kodou', ja='自分の鼓動だけが聞こえる', en='Only your own heartbeat', dist=12)
def _(k):
    s = .95
    def beat(f, seed): return hp(thump(.4, f, f * .52, .03, .09), 60) + bp(noise(.4, seed, .8), 180, 620) * hit(.4, .006, .045) * .9
    return reverb(drive(mix(s, (beat(210, 2610), 0, 1), (beat(260, 2611), .20, .62)), 1.8), .4, .10, hi=1400)


@sound('futon.nagi.ashi', ja='草を揺らさぬ足音', en='A step that stirs no grass', var=3, dist=14)
def _(k):
    s = .42
    heel = thump(s, 250 + 24 * k, 130, .02, .035) * .55
    straw = bp(noise(s, 2620 + k, .3), 480, 2300) * (hit(s, .010, .030) + np.roll(hit(s, .012, .040), n(.075)) * .6) * .9
    return reverb(drive(heel + straw, 1.4), .7, .16)


@sound('futon.nagi.hitotachi', ja='見えない太刀が抜かれる', en='An unseen blade is drawn', dist=48)
def _(k):
    s = 1.7
    t = T(s)
    # 鯉口を切る「チ」→ 鞘走り → 一息で吸い込まれる
    koi = metal(.4, 1900, 2630, .03)[:n(.4)] * .5 + smack(.4, 2631, 900, 5200, .006) * .7
    run = tvf(noise(s, 2632, .2), 1500 + 5200 * np.clip(t / .16, 0, 1) ** 2, 3400 + 8200 * np.clip(t / .16, 0, 1) ** 2, slope=26, res=9) * env(s, (0, 0), (.05, .5), (.15, 1), (.21, .12), (.5, 0), curve=1.3) * 1.1
    cut = tvf(noise(s, 2633, .4), 420 + 900 * np.exp(-t / .05), 1200 + 6400 * np.exp(-t / .05), slope=20, res=8) * np.roll(hit(s, .002, .07), n(.13)) * 1.8
    ring = np.roll(modes(s, 1240 * np.array([1, 1.006, 2.76, 4.1]), [.75, .7, .32, .18], [1, .8, .4, .2], 2634), n(.15)) * .16
    ring = ring * env(s, (0, 0), (.149, 0), (.15, 1), (.9, .6), (s, 0))
    return reverb(drive(mix(s, (koi, 0, .8), (run + cut + ring, .04, 1)), 1.6), .9, .10)


@sound('futon.nagi.tsuba', ja='鍔が鳴る', en='The guard clicks home', dist=32)
def _(k):
    s = 2.6
    kachi = smack(.5, 2640, 620, 4600, .006) * 1.5 + wood(.5, 760, 2641, .030) * 1.1 + thump(.5, 330, 170, .012, .035) * .8
    kin = modes(s, 1480 * np.array([1, 1.005, 2.41, 3.9, 5.6]), [1.2, 1.1, .55, .28, .16], [1, .85, .42, .24, .14], 2642) * .36 * env(s, (0, 1), (1.6, .8), (s, 0))
    return reverb(mix(s, (kachi, 0, 1), (kin, .004, 1)), 1.8, .22)


@sound('futon.nagi.zure', ja='遠くの雲が、ずれていく', en='A far cloud slides apart', dist=128)
def _(k):
    s = 3.4
    t = T(s)
    # 重い石の戸を引くような、遠い擦れ。低音だけにせず 300-900 に胴を置く
    stick = .55 + .45 * np.abs(np.sin(2 * np.pi * (2.6 * t + .5 * t ** 2)))
    drag = tvf(noise(s, 2650, .7), 210 + 60 * np.sin(t * 2.1), 760 + 240 * np.sin(t * 1.3 + 1), slope=22, res=7) * stick * 1.6
    groan = sine(170 + 26 * np.sin(2 * np.pi * .41 * t) - 14 * t) * .35 + sine(255 + 39 * np.sin(2 * np.pi * .41 * t + .2) - 21 * t) * .28 + sine(431 - 30 * t) * .10
    air = bp(noise(s, 2652), 1800, 5200) * .07 * stick
    return reverb(drive((drag + groan + air) * env(s, (0, 0), (.7, .8), (1.9, 1), (s, 0), curve=1.3), 1.5), 1.6, .22)


@sound('futon.nagi.kusa', ja='野の草が、いっせいに落ちる', en='The whole field falls at once', dist=48)
def _(k):
    s = 1.5
    t = T(s)
    fall = grains(s, 1500 * np.exp(-t / .16) + 160 * np.exp(-t / .5), 2660, 500, 3000, (.003, .012)) * env(s, (0, .6), (.04, 1), (.35, .45), (1.1, 0), (s, 0), curve=1.3) * .55
    body = tvf(noise(s, 2661, .5), 320, 900 + 1300 * np.exp(-t / .12), slope=20, res=4) * env(s, (0, 0), (.05, 1), (.30, .5), (1.0, 0), curve=1.5) * 1.7
    soft = np.roll(thump(s, 230, 110, .03, .08), n(.10)) * .6
    return reverb(drive(fall + body + soft, 1.6), .8, .12)


@sound('futon.nagi.ki', ja='斬られた木が倒れる', en='A cut tree crashes down', var=2, dist=48)
def _(k):
    s = 1.8
    r = rng(2670 + k)
    crash_ = thump(s, 260 - 20 * k, 85, .05, .14) * 1.1 + smack(s, 2671 + k, 300, 2600, .04) * 1.2 + wood(s, 240 + 25 * k, 2673 + k, .09) * .9
    leaf = grains(s, 900 * np.exp(-T(s) / .22) + 40, 2675 + k, 700, 3600, (.002, .010)) * env(s, (0, .4), (.06, 1), (.6, .25), (1.2, 0), (s, 0)) * .5
    x = crash_ + leaf
    for i in range(7):
        at = .08 + .75 * r.random()
        x = mix(s, (x, 0, 1), (wood(.3, 420 + 700 * r.random(), 2680 + i, .03) + smack(.3, 2690 + i, 700, 4200, .008), at, .30 * (1 - at)))
    return reverb(drive(x, 1.7), .8, .12)


@sound('futon.nagi.kaeru', ja='風が帰ってくる', en='The wind comes home', dist=128)
def _(k):
    s = 4.2
    t = T(s)
    drum = np.pad(odaiko(1), (0, n(s)))[:n(s)] * 1.25
    front = tvf(noise(s, 2700, .4), 260 + 700 * np.exp(-((t - .35) / .4) ** 2), 1000 + 3600 * np.exp(-((t - .30) / .45) ** 2), slope=18, res=6) * env(s, (0, 0), (.07, .9), (.55, 1), (1.6, .42), (s, 0), curve=1.4) * 1.7
    gale = howl(s, 2702, 430, 170, .55) * env(s, (0, 0), (.3, .9), (1.4, .6), (s, 0), curve=1.3) * .55
    grass = grains(s, 720 * np.exp(-t / 1.1) + 30, 2705, 900, 4200, (.002, .010)) * env(s, (0, 0), (.15, 1), (1.6, .5), (s, 0)) * .55
    # 遠くの尺八が一声、ムラ息で吹き上げる
    from band import shaku_line
    fue = shaku_line([(0, 'D5', .5, 'm'), (.5, 'A5', 2.6, 'sv')], 1.0)
    return reverb(drive(mix(s, (drum + front + gale + grass, 0, 1), (fue / max(1e-6, np.abs(fue).max()), .28, .50)), 1.8), 1.4, .16)


@sound('futon.nagi.hiraku', ja='斬り口が開く', en='The cut opens', var=2, dist=48)
def _(k):
    s = 1.0
    t = T(s)
    rip = tvf(noise(s, 2720 + k, .3), 520 + 700 * np.exp(-t / .05), 1500 + 5200 * np.exp(-t / .06), slope=20, res=7) * hit(s, .0015, .085) * 1.9
    hitb = thump(s, 420 + 30 * k, 150, .02, .07) * 1.2 + smack(s, 2722 + k, 620, 4200, .010) * 1.3
    leaf = grains(s, 420 * np.exp(-t / .25), 2724 + k, 900, 3600, (.002, .008)) * env(s, (0, 1), (.4, .3), (.7, 0), (s, 0)) * .32
    return reverb(drive(rip + hitb + leaf, 1.8), .6, .10)
