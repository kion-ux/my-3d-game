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
