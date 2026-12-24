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


# ---------------------------------------------------------------- 火花散らし

def crackle(s, seed, rate, lo=1500, hi=6500, body=.5):
    """線香花火の爆ぜ: 短い粒の群れ。粒ごとに胴鳴り(300〜800Hz)を付けて小さなスピーカーでも残す"""
    return lp(grains(s, rate, seed, lo * .8, hi * .55, (.001, .006), (.3, 1.0)), 4600) + grains(s, np.asarray(rate) * .5, seed + 1, 320, 900, (.004, .012), (.3, .9)) * body * 1.6


@sound('katon.hibana.cast', ja='火花が弾ける', en='Sparks scatter', var=3, dist=24)
def _(k):
    s = .75
    t = T(s)
    q = 500 + 17 * k
    snap = bp(noise(s, q, .3), 700, 4200) * hit(s, .0005, .012) * 1.9 + sine(glide(s, 640 + 40 * k, 210, .03)) * hit(s, .001, .045) * .9
    puff = tvf(noise(s, q + 1, .9), 220, np.interp(t, [0, .05, s], [900, 3800, 700])) * env(s, (0, 0), (.02, 1), (.16, .35), (s, 0), curve=1.5) * .9
    crk = crackle(s, q + 2, np.interp(t, [0, .03, .18, .45, s], [0, 210, 110, 30, 4]), body=.7)
    return drive(lp(snap + puff + crk * .85, 6000), 1.5)


@sound('katon.hibana.pop', ja='火花が爆ぜる', en='Spark pops', var=4, dist=20)
def _(k):
    s = .30
    q = 560 + 13 * k
    snap = bp(noise(s, q, .4), 800, 3800) * hit(s, .0004, .007) * 1.4 + sine(glide(s, 900 + 90 * k, 330, .02)) * hit(s, .0008, .026) * .8
    return drive(lp(snap + crackle(s, q + 1, np.interp(T(s), [0, .02, .12, s], [0, 90, 40, 0]), body=.8) * .8, 5200), 1.4)


@sound('katon.hibana.drop', ja='火玉が落ちて消える', en='Ember drops and dies', dist=12)
def _(k):
    s = .6
    t = T(s)
    fall = tvf(noise(s, 600, .4), 1800, np.interp(t, [0, .28, s], [7000, 5200, 2400])) * env(s, (0, 0), (.27, 0), (.29, 1), (.4, .4), (s, 0), curve=1.6)
    tick = sine(glide(s, 520, 300, .02)) * mix(s, (hit(s - .28, .001, .03), .28, 1))
    return fall * .8 + tick * .6 + crackle(s, 601, np.interp(t, [0, .28, .35, s], [16, 40, 60, 0])) * .5


# ---------------------------------------------------------------- 不知火

@sound('katon.shiranui.omen', ja='青い怪火が並ぶ', en='Blue foxfires light in a row', dist=48)
def _(k):
    """ぽっ、ぽっ、と点る小さな火と、りんの細い余韻。潮の引くような息"""
    s = 1.9
    t = T(s)
    y = tvf(noise(s, 620, 1.1), 180, 500 + 500 * np.sin(np.pi * t / s)) * swell(s, .45, 1.4, 1.6) * .8
    for i in range(10):
        L, at = .32, .08 + i * .055
        f = 300 * 2 ** ((0, 2, 5, 7, 9, 12, 14, 17, 19, 24)[i] / 12)
        y = mix(s, (y, 0, 1), (sine(glide(L, f * .7, f, .02)) * hit(L, .006, .07) * .55 + tvf(noise(L, 630 + i, .6), 300, 2600) * hit(L, .008, .05) * .5, at, .8))
    b = np.zeros(n(s))
    for f, a in ((587, .5), (622, .32), (1174, .2)):  # 半音のうなりで怪しく
        b += sine(np.full(n(s), f) + 3 * np.sin(2 * np.pi * 3.1 * t)) * a
    return reverb(drive(y + b * env(s, (0, 0), (.25, .5), (.8, .4), (s, 0)) * .5, 1.3), 1.6, .3)


@sound('katon.shiranui.clap', ja='拍子木が鳴る', en='Clappers strike', var=2, dist=48)
def _(k):
    import parts
    s = .7
    return reverb(parts.wood(s, 1080 + 60 * k, 660 + k, .06) * .9 + parts.wood(s, 1330, 664 + k, .05) * .4 + bp(noise(s, 668 + k), 500, 1400) * hit(s, .0005, .018) * .7, 1.0, .22)


@sound('katon.shiranui.pillar', ja='火柱が噴き上がる', en='Fire pillar erupts', var=3, dist=48)
def _(k):
    s = 1.15
    t = T(s)
    q = 680 + 19 * k
    push = sine(glide(s, 190, 62, .06)) * hit(s, .002, .13) * 1.0 + bp(noise(s, q, .5), 380, 1500) * hit(s, .001, .03) * 1.5
    roar = tvf(noise(s, q + 1, .8), 160, np.interp(t, [0, .05, .22, .6, s], [600, 5400, 3200, 1500, 400]), res=4) * env(s, (0, 0), (.03, 1), (.3, .62), (s, 0), curve=1.4) * wobble(s, 24, .45, q + 2) * 1.8
    lift = tvf(noise(s, q + 3, .3), np.interp(t, [0, s], [500, 1900]), np.interp(t, [0, s], [900, 3400]), res=8) * swell(s, .22, 1, 1.8) * .8
    return drive(push + roar + lift + crackle(s, q + 4, np.interp(t, [0, .1, .5, s], [20, 90, 50, 8])) * .4, 1.8)


@sound('katon.shiranui.last', ja='最後の火柱が天を突く', en='Final pillar pierces the sky', dist=80)
def _(k):
    s = 2.8
    t = T(s)
    drum = modes(s, [74, 118, 163, 221], [.42, .28, .2, .14], [1, .7, .45, .3], 700) * hit(s, .001, .5) * 1.2 + bp(noise(s, 701, .3), 420, 2400) * hit(s, .0005, .022) * 1.6
    roar = tvf(noise(s, 702, .85), 150, np.interp(t, [0, .06, .4, 1.4, s], [500, 6200, 3400, 1400, 300]), res=4) * env(s, (0, 0), (.04, 1), (.7, .7), (s, 0), curve=1.3) * wobble(s, 20, .5, 703) * 2
    bell = modes(s, [523, 526, 1240, 1853, 2710], [1.1, 1.1, .7, .5, .3], [.5, .4, .3, .2, .12], 704) * hit(s, .001, 1.0) * .5
    return reverb(drive(drum + roar + bell + crackle(s, 705, np.interp(t, [0, .3, 1.2, s], [20, 110, 50, 6])) * .4, 1.8), 1.8, .2)


# ---------------------------------------------------------------- 灰燼爆

@sound('katon.kaijinbaku.breath', ja='熱い灰を吐き出す', en='Hot ash pours out', dist=32)
def _(k):
    """乾いた重い息。火ではなく砂と灰が擦れる音"""
    s = 1.9
    t = T(s)
    e = env(s, (0, 0), (.06, 1), (.5, .8), (1.0, .35), (s, 0), curve=1.3)
    b = tvf(noise(s, 720, .9), 170, np.interp(t, [0, .10, .7, s], [500, 2300, 1300, 380]), res=2) * wobble(s, 15, .55, 721) * 1.9
    sand = bp(noise(s, 722, .3), 1600, 4200) * wobble(s, 34, .8, 723) * .5
    roll = lp(noise(s, 724, 1.5), 260) * wobble(s, 8, .6, 725) * 1.9
    return drive((b + sand + roll) * e + grains(s, np.interp(t, [0, .3, 1.2, s], [20, 90, 40, 4]), 726, 420, 2400, (.002, .014)) * .4, 1.7)


@sound('katon.kaijinbaku.settle', ja='灰が降り積もる', en='Ash settles', dist=20)
def _(k):
    s = 1.4
    t = T(s)
    return tvf(noise(s, 730, .7), 260, np.interp(t, [0, .3, s], [700, 2400, 600])) * swell(s, .3, 1.3, 1.6) * .9 + grains(s, np.interp(t, [0, .4, s], [10, 60, 4]), 731, 500, 2600, (.002, .012)) * .4


@sound('katon.kaijinbaku.loop', ja='埋み火がくすぶる', en='Embers smoulder', loop=True, dist=20, vol=.75)
def _(k):
    s = 3.0
    t = T(s)
    y = tvf(noise(s, 735, 1.0), 180, 750 + 350 * np.sin(2 * np.pi * t * 2 / s)) * wobble(s, 5, .5, 736) * 1.1
    return loop(drive(y + grains(s, 16, 737, 600, 3600, (.001, .010)) * .7, 1.3), .5)


@sound('katon.kaijinbaku.flint', ja='火打ちが鳴る', en='Flint clicks', dist=48)
def _(k):
    """カチッ。石と鉄の短い二度打ちと、散る火花"""
    s = .55
    st = modes(s, [1420, 2310, 3380, 4700], [.030, .022, .014, .010], [1, .8, .5, .3], 740)
    y = mix(s, (st, 0, .7), (st, .045, 1.2), (bp(noise(s, 741), 900, 5000) * hit(s, .0003, .007), .045, 1.6), (sine(glide(s, 620, 300, .02)) * hit(s, .0006, .03), .045, .7))
    return reverb(drive(y + mix(s, (crackle(s, 742, np.interp(T(s), [0, .02, .25, s], [0, 110, 30, 0])), .05, .6)), 1.5), .7, .14)


@sound('katon.kaijinbaku.fuse', ja='灰の中を火が走る', en='Fire races through the ash', dist=48)
def _(k):
    """息を呑むような上りうなり。赤い筋が雲の中を駆ける"""
    s = .95
    t = T(s)
    e = env(s, (0, 0), (.06, .5), (.55, 1), (.7, .5), (s, 0), curve=1.4)
    up = tvf(noise(s, 745, .5), np.interp(t, [0, .6, s], [300, 1100, 1300]), np.interp(t, [0, .6, s], [700, 3000, 3400]), res=9) * 1.5
    hum = sine(glide(s, 130, 460, .5)) * .35 + saw(glide(s, 66, 232, .5), seed=746) * .16
    return drive((up + lp(hum, 1600)) * e + crackle(s, 747, np.interp(t, [0, .1, .6, s], [20, 120, 180, 0])) * .7 * e, 1.8)


@sound('katon.kaijinbaku.blast', ja='灰が爆ぜる', en='Ash detonates', var=3, dist=64)
def _(k):
    return blast(1.5, 760 + 20 * k, .62)


@sound('katon.kaijinbaku.core', ja='灰燼が大爆発する', en='The ash cloud erupts', dist=80)
def _(k):
    s = 3.4
    t = T(s)
    coal = grains(s, np.interp(t, [0, .25, .5, 1.6, s], [0, 0, 70, 24, 0]), 821, 900, 3600, (.006, .03), q=14) * .6  # 炭が降る硬い音
    b = blast(s, 820, 1.2)
    return b + np.pad(coal, (0, len(b) - len(coal)))


# ---------------------------------------------------------------- 灼熱の息吹

@sound('katon.shakunetsu_ibuki.start', ja='灼熱の息を吐く', en='Scorching breath erupts', dist=40)
def _(k):
    s = 1.25
    t = T(s)
    suck = tvf(noise(s, 840, .4), 500, np.interp(t, [0, .10, s], [900, 3200, 900]), res=6) * env(s, (0, 0), (.09, .8), (.12, 0), (s, 0))
    whoomp = sine(glide(s, 210, 58, .07)) * mix(s, (hit(s, .003, .16), .10, 1)) * 1.1
    fire = tvf(noise(s, 841, .85), 150, np.interp(t, [0, .10, .16, .5, s], [400, 700, 6000, 3000, 900]), res=3) * env(s, (0, 0), (.10, 0), (.13, 1), (.5, .7), (s, 0), curve=1.3) * wobble(s, 24, .45, 842) * 1.9
    return drive(suck + whoomp + fire + grains(s, np.interp(t, [0, .12, .3, s], [0, 0, 90, 20]), 843, 500, 3600, (.001, .012)) * .35, 1.9)


@sound('katon.shakunetsu_ibuki.loop', ja='炎が唸り続ける', en='Flames roar on', loop=True, dist=40)
def _(k):
    s = 3.2
    t = T(s)
    y = tvf(noise(s, 850, .9), 150, 2500 + 900 * np.sin(2 * np.pi * t * 5 / s) + 400 * np.sin(2 * np.pi * t * 13 / s), res=3) * wobble(s, 22, .45, 851) * 1.7
    low = bp(noise(s, 852, 1.2), 90, 420) * wobble(s, 11, .55, 853) * 1.5
    return loop(drive(y + low + bp(noise(s, 854), 2200, 5200) * wobble(s, 17, .7, 855) * .22 + grains(s, 45, 856, 450, 3600, (.001, .012)) * .4, 1.8), .5)


@sound('katon.shakunetsu_ibuki.gust', ja='息を吐き切る', en='Final breath bursts', dist=56)
def _(k):
    s = 1.9
    t = T(s)
    push = sine(glide(s, 175, 46, .09)) * hit(s, .002, .22) * 1.2 + bp(noise(s, 860, .4), 420, 2200) * hit(s, .001, .045) * 1.3
    fly = tvf(noise(s, 861, .8), 170, np.interp(t, [0, .05, .4, 1.2, s], [900, 5200, 2300, 900, 300]), res=5) * env(s, (0, 0), (.02, 1), (.4, .6), (s, 0), curve=1.4) * wobble(s, 19, .5, 862) * 1.9
    return reverb(drive(push + fly + grains(s, np.interp(t, [0, .2, .8, s], [30, 80, 25, 2]), 863, 500, 3600, (.001, .014)) * .35, 1.8), 1.1, .14)


# ---------------------------------------------------------------- 火燕

def flutter(s, seed, beats, f0=900, f1=2600):
    """羽音: 速い羽ばたきで刻まれる火の風。beats=1秒の羽ばたき数の推移"""
    ph = np.cumsum(np.broadcast_to(np.asarray(beats, float), n(s))) / n(1)
    chop = np.maximum(0, np.sin(2 * np.pi * ph)) ** 2.2
    return tvf(noise(s, seed, .6), f0 * .35, f0 + (f1 - f0) * chop) * (.12 + .88 * chop)


@sound('katon.hitsubame.breath', ja='火の渦が巻く', en='A nest of fire swirls', dist=28)
def _(k):
    s = .9
    t = T(s)
    return drive(tvf(noise(s, 870, .8), 180, np.interp(t, [0, .06, .4, s], [600, 4200, 1900, 500]), res=4) * env(s, (0, 0), (.04, 1), (.35, .5), (s, 0), curve=1.4) * 1.7 + sine(glide(s, 260, 120, .05)) * hit(s, .002, .08) * .8 + crackle(s, 871, np.interp(t, [0, .1, s], [30, 70, 5])) * .4, 1.6)


@sound('katon.hitsubame.launch', ja='火燕が飛び立つ', en='Fire swallow takes wing', var=3, dist=32)
def _(k):
    """ばさっ、と羽を打ってから、ぴちっと短い囀りの火鳴り"""
    s = .7
    t = T(s)
    q = 880 + 11 * k
    wing = flutter(s, q, np.interp(t, [0, .2, s], [13, 18, 22])) * env(s, (0, 0), (.015, 1), (.3, .55), (s, 0), curve=1.3) * 1.6
    f = np.interp(t, [0, .05, .09, .13, .20, s], [1500, 2500 + 160 * k, 1900, 2900 + 120 * k, 2100, 1900])
    chirp = sine(f) * env(s, (0, 0), (.04, 0), (.055, 1), (.09, .35), (.12, .9), (.20, 0), (s, 0)) * .28
    return drive(wing + chirp + crackle(s, q + 1, np.interp(t, [0, .05, .3, s], [60, 60, 20, 0])) * .35, 1.5)


@sound('katon.hitsubame.turn', ja='火燕が身を翻す', en='Fire swallow wheels', var=3, dist=32)
def _(k):
    s = .6
    t = T(s)
    q = 920 + 11 * k
    f = np.interp(t, [0, .22, s], [700, 2500 + 150 * k, 1100])
    cut = tvf(noise(s, q, .3), f * .6, f * 1.35, res=10) * swell(s, .36, 1.8, 1.8) * 1.6
    return drive(cut + flutter(s, q + 1, 24) * swell(s, .5, 1.5, 1.5) * .6, 1.5)


@sound('katon.hitsubame.burst', ja='火燕が突き刺さる', en='Fire swallow strikes', var=3, dist=40)
def _(k):
    s = .95
    t = T(s)
    q = 960 + 13 * k
    stab = bp(noise(s, q, .3), 700, 3800) * hit(s, .0004, .014) * 1.7 + sine(glide(s, 330, 105, .045)) * hit(s, .0015, .085) * 1.1
    puff = tvf(noise(s, q + 1, .8), 190, np.interp(t, [0, .04, .25, s], [900, 4600, 1900, 500]), res=3) * env(s, (0, 0), (.02, 1), (.25, .45), (s, 0), curve=1.5) * 1.5
    fall = flutter(s, q + 2, np.interp(t, [0, s], [16, 7]), 700, 1700) * env(s, (0, 0), (.2, .5), (.5, .3), (s, 0)) * .7
    return drive(stab + puff + fall + crackle(s, q + 3, np.interp(t, [0, .1, .5, s], [80, 80, 20, 0])) * .45, 1.7)


# ---------------------------------------------------------------- 炎蛇縛

def rustle(s, seed, rate=17):
    """鱗が土をこする音。ざらついた帯域雑音を、胴のくねりで波打たせる"""
    return (tvf(noise(s, seed, .4), 900, 3600) * wobble(s, rate, .85, seed + 1) ** 1.5 + bp(noise(s, seed + 2, .8), 260, 850) * wobble(s, rate * .4, .7, seed + 3) * 1.2 + grains(s, 90, seed + 4, 1200, 4800, (.001, .006)) * .5)


def hiss(s, seed, peak_at=.25):
    """蛇の威嚇。舌の震えが混じる"""
    x = tvf(noise(s, seed), 2300, 7200) * (.75 + .25 * np.sign(sine(np.full(n(s), 38.0))))
    return x * swell(s, peak_at, 1.6, 1.4) + bp(noise(s, seed + 1), 700, 1900) * swell(s, peak_at, 2, 2) * .5


@sound('katon.enja_baku.cast', ja='炎の大蛇が土を割る', en='A fire serpent breaks the ground', dist=48)
def _(k):
    s = 1.5
    t = T(s)
    slap = bp(noise(s, 1500, .4), 420, 3600) * hit(s, .0004, .016) * 1.7 + sine(glide(s, 260, 74, .05)) * hit(s, .0015, .12) * 1.3
    split = grains(s, np.interp(t, [0, .07, .3, .8, s], [0, 190, 90, 12, 0]), 1501, 300, 2800, (.002, .018)) * .8
    roar = tvf(noise(s, 1502, .9), 170, np.interp(t, [0, .1, .4, s], [600, 4200, 1900, 400]), res=3) * env(s, (0, 0), (.08, .3), (.16, 1), (.6, .5), (s, 0), curve=1.3) * 1.6
    snake = mix(s, (hiss(1.0, 1503), .22, .9))
    return drive(slap + split + roar + snake + crackle(s, 1504, np.interp(t, [0, .2, s], [10, 60, 8])) * .4, 1.8)


@sound('katon.enja_baku.slither', ja='大蛇の鱗が地をこする', en='Burning scales rasp', loop=True, dist=28)
def _(k):
    s = 2.4
    fire = tvf(noise(s, 1521, 1), 150, 1500) * wobble(s, 15, .6, 1522) * .9
    return loop(drive(rustle(s, 1520) * .8 + fire + crackle(s, 1523, np.full(n(s), 26.0)) * .4, 1.5))


@sound('katon.enja_baku.coil', ja='大蛇が巻きつく', en='The serpent coils tight', dist=40)
def _(k):
    s = 1.5
    t = T(s)
    q = noise(s, 1540, .3)
    out = np.zeros(n(s))
    for i, a in enumerate((0, .16, .30, .43)):  # 一巻きごとに短く高く締まる
        L = .34 - .03 * i
        out = mix(s, (out, 0, 1), (tvf(noise(L, 1541 + i, .3), 420 + 160 * i, 2100 + 420 * i, res=5) * swell(L, .4, 1.8, 1.8), a, 1.5), (sine(glide(L, 240 + 26 * i, 118, .05)) * hit(L, .003, .07), a + .1, .9))
    rope = tvf(q, np.interp(t, [0, .5, .8, s], [300, 520, 900, 600]), np.interp(t, [0, .5, .8, s], [700, 1100, 1900, 1100]), res=9) * wobble(s, 44, .9, 1546) * env(s, (0, 0), (.45, .3), (.7, 1), (1.1, .2), (s, 0)) * .8
    bite = bp(noise(s, 1549, .35), 480, 3400) * hit(s, .0004, .02) * 1.5 + sine(glide(s, 290, 120, .04)) * hit(s, .001, .08)
    return drive(bite + out + rope + mix(s, (hiss(.9, 1547, .35), .55, .8)) + crackle(s, 1548, np.full(n(s), 30.0)) * env(s, (0, 1), (s, 0)) * .4, 1.7)


@sound('katon.enja_baku.squeeze', ja='大蛇が締め上げる', en='Coils constrict', var=3, dist=36)
def _(k):
    s = .8
    t = T(s)
    q = 1570 + 11 * k
    creak = tvf(noise(s, q, .3), np.interp(t, [0, .12, .4, s], [260, 620 + 40 * k, 480, 300]), np.interp(t, [0, .12, .4, s], [520, 1300 + 90 * k, 900, 600]), res=13) * wobble(s, 52, .95, q + 1) * env(s, (0, 0), (.02, .7), (.12, 1), (.4, .4), (s, 0)) * 1.7
    grip = sine(glide(s, 210, 92, .06)) * hit(s, .003, .13) * 1.1 + bp(noise(s, q + 2, .5), 380, 2200) * hit(s, .001, .03) * 1.1
    vent = tvf(noise(s, q + 3, .5), 900, 4600) * env(s, (0, 0), (.10, 0), (.15, 1), (.45, .2), (s, 0)) * .8
    return drive(creak + grip + vent + crackle(s, q + 4, np.interp(t, [0, .15, s], [10, 90, 5])) * .5, 1.8)


@sound('katon.enja_baku.crush', ja='大蛇の体が白く灼ける', en='The coils burn white', dist=48)
def _(k):
    s = .62
    t = T(s)
    e = env(s, (0, 0), (.40, 1), (.46, .9), (s, 0), curve=1.8)
    rise = tvf(noise(s, 1610, .5), np.interp(t, [0, .45, s], [260, 1500, 1500]), np.interp(t, [0, .45, s], [700, 5200, 4000]), res=6) * e * 1.5
    tone = saw(np.interp(t, [0, .45, s], [90, 330, 330])) * e * .22
    return drive(rise + tone + hiss(s, 1611, .7) * .7 + crackle(s, 1612, np.interp(t, [0, .45, s], [10, 120, 20])) * .5, 1.8)


@sound('katon.enja_baku.burst', ja='とぐろが弾け飛ぶ', en='The coils burst apart', dist=80)
def _(k):
    s = 2.4
    t = T(s)
    whip = mix(s, (tvf(noise(.4, 1630, .3), 500, np.interp(T(.4), [0, .1, .4], [1200, 4600, 900]), res=6) * swell(.4, .2, 1.4, 2), 0, 1.4))
    scales = grains(s, np.interp(t, [0, .08, .4, 1.3, s], [0, 130, 60, 14, 0]), 1631, 1700, 5200, (.004, .03)) * .55
    drum = sine(glide(s, 172, 74, .07)) * hit(s, .001, .34) * 1.1 + bp(noise(s, 1632), 380, 1100) * hit(s, .001, .05) * .7
    return mix(4.2, (blast(s, 1633, .8), 0, 1.0), (drive(whip + drum, 1.5), 0, .75), (scales, 0, 1))


# ---------------------------------------------------------------- 紅蓮大玉・満開

@sound('katon.guren_ohdama.saku', ja='紅い蓮が咲く', en='A crimson lotus blooms', dist=96)
def _(k):
    """花弁が風を切って開き（重い布の羽ばたき）、息を吸うようにすぼんで切れる"""
    s = 1.0
    t = T(s)
    flap = sum(mix(s, (whoosh_(.34, 380 + i, 260 + 60 * i, 2100 + 300 * i), .02 + .05 * i, .9 - .08 * i)) for i in range(5))
    boom = sine(glide(s, 150, 44, .10)) * hit(s, .003, .22) * 1.5 + tvf(noise(s, 390, 1.0), 90, 260 + 2600 * np.exp(-t / .12)) * hit(s, .003, .16) * 1.5
    u = np.clip((t - .46) / .5, 0, 1)
    suck = tvf(noise(s, 391, .6), 180 + 500 * u, 500 + 5200 * u ** 1.6, res=5) * u ** 1.8 * (t < s - .03) * 1.5
    pitch_ = drive(saw(62 * 2 ** (1.6 * u), s, 392), 3) * u ** 2 * .35
    return drive((flap + boom + suck + pitch_) * env(s, (0, 1), (s - .035, 1), (s, 0)), 1.5)


def whoosh_(s, seed, lo, hi):
    return tvf(noise(s, seed, .8), lo * .4, lo + (hi - lo) * swell(s, .3), res=3) * swell(s, .3, 1.6, 2.2) * 2


@sound('katon.guren_ohdama.mankai', ja='満開の蓮が爆ぜる', en='The full bloom explodes', dist=128)
def _(k):
    s = 5.0
    low = drive(sine(glide(2.0, 170, 36, .15)) * hit(2.0, .001, .52, .05) * 2.4 + bp(noise(2.0, 395, .8), 130, 1200) * hit(2.0, .001, .22) * 2.0, 2.4)
    return mix(s, (blast(s, 396, 1.9), 0, 1), (low, .002, .9), (blast(2.6, 397, .9), .19, .45), (breath(2.4, 398, 1.4) * env(2.4, (0, 0), (.4, 1), (2.4, 0)), .25, .5))
