"""火遁"""
from dsp import *
from nksound import sound
from parts import bell, koto, metal, smack, thump, wood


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


# ---------------------------------------------------------------- 炎龍咆哮

def ryuu(s, seed, pts, f, rough=1.0, open_=None):
    """龍の声。喉の唸り（ざらついた鋸波）を、口の開きに合わせて動く二つの共鳴に通す。pts=時刻、f=高さ(Hz)"""
    t = T(s)
    jit = 1 + .045 * rough * (wobble(s, 31, 1, seed) - .5) + .02 * (wobble(s, 7, 1, seed + 1) - .5)
    f0 = np.interp(t, pts, f) * jit
    o = np.interp(t, pts, open_ if open_ else [1.0] * len(pts))
    v = saw(f0) + .8 * saw(f0 * .5) + .45 * saw(f0 * 1.507) + noise(s, seed + 2, .4) * .55
    v = v * (1 - .55 * rough * (.5 + .5 * sine(f0 * .25)))  # 喉の震え
    low, mid = tvf(v, 170 + 60 * o, 420 + 520 * o, res=5), tvf(v, 700 + 500 * o, 1500 + 1700 * o, res=7)
    return drive(low * 1.1 + mid * 1.25 + tvf(noise(s, seed + 3), 1800, 5200) * .12 * o, 2.4)


def jaws(s, seed, size=1.0):
    """噛み合う牙。硬い当たりが続けて四つ、少しずれて鳴る"""
    out = np.zeros(n(s))
    for i, (a, g) in enumerate(((0, 1.0), (.011, .7), (.026, .5), (.041, .3))):
        out = mix(s, (out, 0, 1), (modes(min(s, .4), [f / size for f in (610, 1130, 1740, 2680, 3900)], (.05, .035, .025, .015, .010), (1, .9, .8, .5, .35), seed + i), a, g))
    return out + bp(noise(s, seed + 9, .2), 500, 4200) * hit(s, .0004, .012) * 1.2


@sound('katon.enryu_houkou.rise', ja='炎龍が地を割って立つ', en='A flame dragon rears from the earth', dist=64)
def _(k):
    s = 2.0
    t = T(s)
    crack = bp(noise(s, 1700, .4), 380, 3400) * hit(s, .0005, .022) * 1.6 + sine(glide(s, 230, 66, .06)) * hit(s, .0015, .16) * 1.3
    rubble = grains(s, np.interp(t, [0, .06, .4, 1.0, s], [0, 210, 90, 14, 0]), 1701, 260, 2600, (.002, .020)) * .8
    fire = tvf(noise(s, 1702, .9), 160, np.interp(t, [0, .12, .5, s], [500, 4300, 1700, 420]), res=3) * env(s, (0, 0), (.06, .4), (.18, 1), (.7, .45), (s, 0), curve=1.3) * 1.5
    voice = ryuu(1.7, 1703, [0, .18, .5, 1.0, 1.7], [70, 118, 150, 104, 72], 1.0, [.1, .5, 1, .5, .1]) * env(1.7, (0, 0), (.16, .7), (.45, 1), (1.0, .5), (1.7, 0))
    return reverb(drive(crack + rubble + fire + mix(s, (voice, .12, .95)) + crackle(s, 1704, np.interp(t, [0, .2, s], [10, 70, 8])) * .4, 1.7), .9, .14, tail=False)


@sound('katon.enryu_houkou.loop', ja='炎龍が喉を鳴らす', en='The flame dragon rumbles', loop=True, dist=36)
def _(k):
    s = 2.8
    t = T(s)
    fire = tvf(noise(s, 1720, .9), 170, 1500) * wobble(s, 13, .6, 1721) + tvf(noise(s, 1722, .3), 1500, 4600) * wobble(s, 17, .8, 1723) * .28
    purr = ryuu(s, 1724, [0, s * .5, s], [84, 96, 84], 1.1, [.15, .45, .15]) * (.5 + .3 * np.sin(2 * np.pi * t / s))
    return loop(drive(fire * .9 + purr * .55 + crackle(s, 1725, np.full(n(s), 30.0)) * .45, 1.5))


@sound('katon.enryu_houkou.bark', ja='炎龍が吼える', en='The flame dragon roars', var=3, dist=56)
def _(k):
    s = .95
    t = T(s)
    q = 1740 + 20 * k
    f = 1 + .07 * (k - 1)
    voice = ryuu(s, q, [0, .05, .18, .5, s], [120 * f, 215 * f, 180 * f, 120 * f, 78 * f], .9, [.3, 1, 1, .5, .1]) * env(s, (0, 0), (.012, .9), (.10, 1), (.35, .6), (s, 0), curve=1.4)
    puff = tvf(noise(s, q + 5, .7), 260, np.interp(t, [0, .04, .3, s], [900, 4600, 1500, 500]), res=3) * env(s, (0, 0), (.02, 1), (.3, .4), (s, 0), curve=1.5) * 1.3
    kick = sine(glide(s, 240, 88, .04)) * hit(s, .001, .08) * 1.1 + bp(noise(s, q + 6, .4), 420, 3000) * hit(s, .0005, .012)
    return reverb(drive(voice * 1.1 + puff + kick + crackle(s, q + 7, np.interp(t, [0, .1, s], [20, 70, 5])) * .35, 1.8), .7, .12)


@sound('katon.enryu_houkou.bite', ja='龍の顎が閉じて爆ぜる', en='Dragon jaws snap shut', var=3, dist=48)
def _(k):
    s = 1.1
    q = 1800 + 20 * k
    snap = jaws(s, q, 1.0 + .09 * k) * 1.2
    body = tvf(noise(s, q + 13, .6), 260, 1900, res=3) * hit(s, .002, .13) * 1.5  # 顎の中で火が爆ぜる胴鳴り
    return mix(1.4, (snap, 0, 1.0), (carry(blast(s, q + 11, .55 + .05 * k), .30), .012, .85), (body, .02, .9))


@sound('katon.enryu_houkou.gather', ja='龍の口に火が集まる', en='Fire gathers in the dragon\'s maw', dist=56)
def _(k):
    s = .62
    t = T(s)
    e = env(s, (0, 0), (.50, 1), (.56, .8), (s, 0), curve=1.7)
    suck = tvf(noise(s, 1870, .4), np.interp(t, [0, .56, s], [240, 1700, 1900]), np.interp(t, [0, .56, s], [650, 5600, 5600]), res=7) * e * 1.4
    tone = saw(np.interp(t, [0, .56, s], [92, 392, 392])) * e * .20 + sine(np.interp(t, [0, .56, s], [240, 980, 980])) * e * .22
    drops = np.zeros(n(s))
    for i in range(5):  # 赤い火の玉が一つずつ飲まれる
        drops = mix(s, (drops, 0, 1), (sine(glide(.12, 420 + 110 * i, 900 + 160 * i, .05)) * hit(.12, .004, .035), .09 + .085 * i, .5))
    growl = ryuu(s, 1871, [0, .56, s], [72, 150, 150], 1.0, [.1, .7, .7]) * e * .45
    return drive(suck + tone + drops + growl + crackle(s, 1872, np.interp(t, [0, .55, s], [10, 130, 10])) * .4, 1.7)


@sound('katon.enryu_houkou.launch', ja='炎龍が咆哮して飛び込む', en='The flame dragon lunges with a roar', dist=96)
def _(k):
    s = 2.2
    t = T(s)
    voice = ryuu(s, 1890, [0, .06, .3, .9, 1.5, s], [150, 262, 236, 190, 110, 76], 1.0, [.4, 1, 1, .9, .4, .1]) * env(s, (0, 0), (.010, .9), (.12, 1), (.9, .8), (1.5, .3), (s, 0))
    high = ryuu(s, 1896, [0, .06, .3, .9, s], [310, 540, 470, 360, 180], .7, [.6, 1, 1, .7, .2]) * env(s, (0, 0), (.03, .8), (.5, .7), (1.2, .1), (s, 0)) * .45
    rush = tvf(noise(s, 1891, .7), np.interp(t, [0, .3, s], [420, 260, 160]), np.interp(t, [0, .05, .4, s], [1400, 6200, 2600, 500]), res=3) * env(s, (0, 0), (.02, 1), (.5, .6), (s, 0), curve=1.3) * 1.3
    drum = sine(glide(s, 178, 72, .07)) * hit(s, .001, .36) * 1.2 + bp(noise(s, 1892, .3), 360, 2600) * hit(s, .0005, .022) * 1.3
    return reverb(drive(voice * 1.15 + high + rush + drum, 1.9), 1.3, .18)


@sound('katon.enryu_houkou.fall', ja='大龍の牙が天地から噛み合う', en='Heaven and earth bite down', dist=112)
def _(k):
    s = 3.0
    t = T(s)
    snap = mix(s, (jaws(1.0, 1910, 1.9), 0, 1.5), (jaws(1.0, 1920, 1.35), .02, .9))
    drum = sine(glide(s, 150, 58, .09)) * hit(s, .001, .5) * 1.2 + bp(noise(s, 1930, .4), 320, 1900) * hit(s, .001, .05) * 1.0
    soar = mix(s, (ryuu(1.9, 1931, [0, .5, 1.1, 1.9], [150, 300, 250, 120], .9, [.3, 1, .8, .1]) * env(1.9, (0, 0), (.4, 1), (1.0, .6), (1.9, 0)), .22, .55))
    rock = grains(s, np.interp(t, [0, .1, .5, 1.6, s], [0, 150, 70, 16, 0]), 1932, 260, 2800, (.002, .02)) * .6
    return mix(4.4, (snap, 0, .9), (carry(blast(s, 1933, 1.15), .42), .07, 1.0), (drive(drum + soar + rock, 1.6), .06, .8))


# ---------------------------------------------------------------- 朱雀天翔

def tori(s, seed, pts, f, bright=1.0):
    """神鳥の声。笙のように重なった倍音に、篳篥のざらつきと細かな震えを足す"""
    t = T(s)
    f0 = np.interp(t, pts, f) * (1 + .012 * np.sin(2 * np.pi * 7.5 * t) + .02 * (wobble(s, 23, 1, seed) - .5))
    v = sine(f0) + .55 * sine(f0 * 1.5) + .42 * sine(f0 * 2.003) + .25 * sine(f0 * 3.01) + .22 * bright * tvf(saw(f0), 900, 5200)
    return v * .5 + bp(noise(s, seed + 1), 1800, 5600) * .10


def wing(s, seed, size=1.0, peak_at=.35):
    """大きな翼の一打ち。布を張る低い風と、羽根のそよぎ"""
    t = T(s)
    e = swell(s, peak_at, 2.0, 1.7)
    body = tvf(noise(s, seed, .8), 150 / size, np.interp(t, [0, s * peak_at, s], [380, 1700 / size ** .5, 420]), res=4) * e * 1.6
    air = tvf(noise(s, seed + 1, .1), 1300, 5200) * e ** 1.6 * (.6 + .4 * np.sign(sine(np.full(n(s), 46.0 / size)))) * .45
    return body + air


@sound('katon.suzaku.unfold', ja='朱雀が翼をひらく', en='The vermilion bird unfolds', dist=56)
def _(k):
    s = 1.9
    t = T(s)
    sizzle = crackle(s, 2001, np.interp(t, [0, .3, .5, s], [30, 120, 60, 8])) * .5
    rise = tvf(noise(s, 2002, .5), 380, np.interp(t, [0, .32, .5, s], [700, 3800, 2200, 700]), res=5) * env(s, (0, 0), (.30, .8), (.36, 1), (.9, .3), (s, 0), curve=1.4) * 1.2
    clap = bp(noise(s, 2003, .3), 420, 3800) * hit(s, .0005, .02) * 1.4 + sine(glide(s, 260, 96, .05)) * hit(s, .001, .12)
    voice = tori(1.0, 2004, [0, .1, .4, 1.0], [520, 880, 1040, 760]) * swell(1.0, .3, 1.5, 1.6)
    return reverb(drive(sizzle + rise + mix(s, (clap, .30, 1.1), (wing(.7, 2005, 1.0), .26, 1.2), (wing(.7, 2008, 1.1), .82, .9), (voice, .34, .42)), 1.6), 1.0, .16, tail=False)


@sound('katon.suzaku.loop', ja='燃える翼がはためく', en='Burning wings beat', loop=True, dist=48)
def _(k):
    s = 2.4
    beats = np.zeros(n(s))
    for i in range(3):
        beats = mix(s, (beats, 0, 1), (wing(.78, 2020 + 3 * i, 1.15, .4), i * .8, 1.0))
    fire = tvf(noise(s, 2030, .7), 260, 2400) * wobble(s, 14, .6, 2031) * .55
    return loop(drive(beats + fire + crackle(s, 2032, np.full(n(s), 34.0)) * .45, 1.5))


@sound('katon.suzaku.pass', ja='朱雀が頭上を渡る', en='The vermilion bird sweeps overhead', dist=72)
def _(k):
    s = 1.7
    t = T(s)
    bend = np.interp(t, [0, .5, .9, s], [1.12, 1.06, .84, .78])  # 通り過ぎると音が下がる
    wind = tvf(noise(s, 2040, .6), 260 * bend, np.interp(t, [0, .55, 1.0, s], [900, 4800, 1500, 500]), res=5) * swell(s, .36, 2.4, 1.6) * 1.8
    hum = (saw(118 * bend) + .7 * saw(177 * bend)) * swell(s, .38, 2.2, 1.8) * .30
    feather = tvf(noise(s, 2042), 2200, 6000) * swell(s, .38, 3, 2) * (.6 + .4 * np.sign(sine(41 * bend))) * .5
    return drive(wind + hum + feather + crackle(s, 2043, np.interp(t, [0, .6, s], [8, 90, 10])) * .45, 1.7)


@sound('katon.suzaku.cry', ja='朱雀が天で鳴く', en='The vermilion bird cries from the sky', dist=96)
def _(k):
    s = 1.0
    a = tori(s, 2060, [0, .05, .22, .5, s], [760, 1180, 1320, 1220, 640], 1.2) * env(s, (0, 0), (.02, .9), (.2, 1), (.55, .7), (s, 0))
    b = tori(s, 2064, [0, .07, .25, .5, s], [505, 785, 880, 812, 430], 1.4) * env(s, (0, 0), (.05, .8), (.3, 1), (.55, .6), (s, 0)) * .8
    sun = bell(440, s, 2068, .7) * .5
    suck = tvf(noise(s, 2069, .4), 400, 4200, res=4) * env(s, (0, 0), (.2, .2), (.62, 1), (.72, 0), (s, 0), curve=1.6) * .6
    return reverb(drive(a + b + sun + suck, 1.7), 1.4, .24)


@sound('katon.suzaku.fall', ja='朱雀が天から落ちる', en='The vermilion bird crashes down', dist=112)
def _(k):
    s = 3.0
    t = T(s)
    gong = mix(s, (bell(196, 2.8, 2080, 1.5), 0, .55), (bell(294, 2.4, 2084, 1.1), .01, .35))
    drum = sine(glide(s, 162, 62, .08)) * hit(s, .001, .45) * 1.2 + bp(noise(s, 2085, .3), 400, 3200) * hit(s, .0005, .03) * 1.2
    wings = mix(s, (wing(.9, 2086, 1.5, .25), .03, 1.4), (wing(.8, 2089, 1.6, .4), .75, .7))
    voice = mix(s, (tori(1.4, 2090, [0, .1, .6, 1.4], [660, 1100, 1240, 700], 1.3) * swell(1.4, .3, 1.5, 1.8), .12, .42))
    ash = grains(s, np.interp(t, [0, .3, 1.0, s], [0, 40, 70, 0]), 2094, 1600, 5200, (.004, .03)) * .4
    return mix(4.4, (blast(s, 2095, 1.1), 0, 1.0), (drive(gong + drum + wings + voice + ash, 1.5), 0, .85))


@sound('katon.suzaku.mercy', ja='燃え残りの羽が傷を癒やす', en='Smouldering feathers mend wounds', dist=20)
def _(k):
    s = 2.6
    out = np.zeros(n(s))
    for i, f in enumerate((587, 659, 880, 988, 1175, 880)):  # 羽が触れるたびに、細い鈴の音
        out = mix(s, (out, 0, 1), (bell(f, 1.1, 2110 + i, .45), .05 + .33 * i, .42), (koto(f / 2, 1.0, 2120 + i, .4), .06 + .33 * i, .35))
    warm = tvf(noise(s, 2130, .8), 240, 1100) * swell(s, .3, 1.5, 1.5) * .30
    return reverb(out + warm + crackle(s, 2131, np.interp(T(s), [0, .4, s], [4, 22, 3])) * .30, 1.4, .25)


# ------------------------------------------------------------ 隕星落とし

def rockfall(s, rate, seed, lo=180, hi=2600):
    """岩が割れてこすれる音。低い胴と乾いた角の音を重ねる"""
    return grains(s, rate, seed, lo, 900, (.02, .09)) * .9 + grains(s, np.asarray(rate) * 1.6, seed + 1, 700, hi, (.004, .03)) * .7


@sound('katon.insei_otoshi.yobu', ja='掌の火が天へ昇る', en='A flame climbs to the heavens', dist=56)
def _(k):
    s = 1.5
    t = T(s)
    gather = tvf(noise(s, 3001, .5), 500, np.interp(t, [0, .14, .2, s], [900, 4200, 1200, 400]), res=5) * env(s, (0, 0), (.13, 1), (.2, .1), (s, 0)) * .9
    launch = tvf(noise(s, 3003, .6), np.interp(t, [0, .15, .6, s], [300, 300, 1500, 2600]), np.interp(t, [0, .15, .6, s], [900, 2800, 4200, 5200]), res=6) * env(s, (0, 0), (.15, 0), (.17, 1), (.55, .55), (s, 0), curve=1.3) * 1.3
    whistle = sine(np.interp(t, [0, .15, .6, s], [420, 420, 1180, 1650])) * wobble(s, 24, .3, 3004) * env(s, (0, 0), (.15, 0), (.19, .5), (.6, .3), (s, 0)) * .32
    drum = mix(s, (sine(glide(.9, 210, 84, .06)) * hit(.9, .001, .24) + bp(noise(.9, 3005, .3), 500, 3200) * hit(.9, .0005, .02), .15, 1.1))
    return reverb(drive(gather + launch + whistle + drum + crackle(s, 3006, np.interp(t, [0, .2, s], [20, 90, 10])) * .4, 1.6), 1.2, .18, tail=False)


@sound('katon.insei_otoshi.wareru', ja='天が割れる', en='The sky cracks open', dist=160)
def _(k):
    s = 3.4
    t = T(s)
    # 大きな器にひびが走る: 乾いた一撃、走る罅、欠けて落ちる破片、割れ鐘
    snap = hp(noise(s, 3010), 1300) * hit(s, .0004, .016) * 1.5 + bp(noise(s, 3011, .4), 260, 1700) * hit(s, .001, .07) * 1.6
    run = grains(s, np.interp(t, [0, .03, .4, .55, s], [0, 230, 120, 10, 0]), 3012, 900, 5600, (.002, .02)) * .9
    brk = mix(s, (drive(bp(noise(2.0, 3014, .7), 170, 1900) * hit(2.0, .001, .26) * 2 + sine(glide(2.0, 190, 62, .1)) * hit(2.0, .001, .4), 1.8), .44, 1.2))
    shards = np.zeros(n(s))
    r = np.random.default_rng(3015)
    for i in range(15):
        shards = mix(s, (shards, 0, 1), (metal(.9, r.uniform(620, 2100), 3020 + i, .22, .8), .46 + 1.7 * r.random() ** 1.4, r.uniform(.05, .16)))
    gong = mix(s, (bell(123, 3.2, 3040, 1.9), .0, .50), (bell(131, 2.8, 3041, 1.6), .44, .42))
    return reverb(drive(squash(snap + run + brk, .8) + shards + gong, 1.4) * env(s, (0, 1), (.08, .9), (.40, .35), (.445, 1), (1.0, .55), (s, .15)), 2.4, .26)


@sound('katon.insei_otoshi.semaru', ja='燃える星が迫る', en='The burning star looms', dist=160)
def _(k):
    s = 3.05  # 61tick。無音の一拍へ吸い込まれて切れる
    t = T(s)
    q = t / s
    roar = tvf(noise(s, 3050, .9), 150, 420 + 2600 * q ** 1.8, res=4) * wobble(s, 11, .4, 3051) * (.18 + .82 * q ** 1.5) * 1.9
    groan = (saw(np.interp(t, [0, 1.5, s], [92, 84, 71]) * (1 + .012 * np.sin(2 * np.pi * 3.1 * t))) + .8 * saw(np.interp(t, [0, 1.5, s], [138.6, 125, 107])))
    groan = bp(groan, 180, 1300) * wobble(s, 6, .5, 3052) * (.15 + .85 * q ** 1.3) * .75
    suckin = tvf(noise(s, 3053, .3), 700 + 1500 * q, 2400 + 3600 * q, res=6) * (q ** 2.6) * .85
    rocks = rockfall(s, np.interp(t, [0, .5, s], [2, 12, 58]), 3054) * (.3 + .7 * q) * .8
    drums = np.zeros(n(s))
    at, gap = .25, .56
    while at < s - .22:  # 近づくほど詰まる太鼓
        drums = mix(s, (drums, 0, 1), (sine(glide(.6, 176, 74, .06)) * hit(.6, .001, .17) + bp(noise(.6, 3060, .3), 350, 2200) * hit(.6, .0006, .02) * .8, at, .55 + .55 * at / s))
        at, gap = at + gap, max(.15, gap * .84)
    return drive(roar + groan + suckin + rocks + drums, 1.8) * env(s, (0, 0), (.25, .7), (s - .10, 1), (s - .015, 0), (s, 0))


@sound('katon.insei_otoshi.ochiru', ja='星が一気に落ちる', en='The star plunges', dist=160)
def _(k):
    s = .55
    t = T(s)
    q = np.clip(t / .36, 0, 1)
    rip = tvf(noise(s, 3070, .4), 260 + 300 * q, 1400 + 5200 * q ** 1.4, res=6) * (.35 + .65 * q) * 1.8
    howl = (saw(np.interp(t, [0, .36, s], [330, 158, 140])) + .7 * saw(np.interp(t, [0, .36, s], [497, 236, 210]))) * .42 * (.3 + .7 * q)
    return drive(rip + bp(howl, 200, 3200) + rockfall(s, 80, 3071) * .6, 2.2) * env(s, (0, 0), (.012, .9), (.36, 1), (s, 0))


@sound('katon.insei_otoshi.chakudan', ja='星が地を砕く', en='The star shatters the earth', dist=240)
def _(k):
    s = 6.2
    t = T(s)
    crack = hp(noise(s, 3080), 1200) * hit(s, .0004, .022) * 1.6 + bp(noise(s, 3081, .4), 220, 2400) * hit(s, .0006, .10) * 2.2
    first = blast(s, 3082, 1.5)[:n(s)]
    second = mix(s, (blast(4.6, 3092, 1.25)[:n(4.6)], .30, .72))  # 二つ目の衝撃波
    ground = rockfall(s, np.interp(t, [0, .05, .5, 1.6, 3.4, s], [0, 170, 110, 46, 14, 0]), 3100) * 1.2
    roll = tvf(noise(s, 3102, 1.0), 170, np.interp(t, [0, .3, 1.6, s], [2600, 1700, 760, 320]), res=3) * env(s, (0, 0), (.18, 1), (1.2, .62), (3.4, .22), (s, 0)) * wobble(s, 8, .55, 3103) * 1.5
    gong = mix(s, (bell(98, 5.2, 3104, 2.6), .02, .62), (bell(147, 4.0, 3105, 1.8), .03, .34))
    ash = crackle(s, 3106, np.interp(t, [0, .8, 2.4, s], [0, 40, 70, 12])) * .38
    fall = env(s, (0, 1), (.10, 1), (.27, .62), (.33, .92), (.8, .55), (1.8, .30), (3.4, .16), (s, .02))
    return reverb(drive(squash(crack + first + second + ground, .75) * 1.1 + roll + gong + ash, 1.6) * fall, 2.6, .20, hi=4200)


@sound('katon.insei_otoshi.hyuu', ja='子星が降る', en='A lesser star falls', var=3, dist=64)
def _(k):
    s = .62
    t = T(s)
    q = t / s
    f = np.interp(q, [0, 1], [1500 - 160 * k, 620 - 50 * k])
    air = tvf(noise(s, 3120 + k, .4), f * .8, f * 2.6, res=8) * (.2 + .8 * q ** 1.4) * 1.3
    return drive(air + sine(f) * .22 * q + crackle(s, 3130 + k, 60) * .3, 1.6) * env(s, (0, 0), (.06, .5), (.55, 1), (s, 0))


@sound('katon.insei_otoshi.koboshi', ja='子星が地に爆ぜる', en='A lesser star bursts', var=3, dist=72)
def _(k):
    s = 1.5
    return mix(s, (hp(blast(s, 3140 + 12 * k, .62)[:n(s)], 95), 0, 1.0), (rockfall(s, np.interp(T(s), [0, .02, .3, 1.0], [0, 150, 40, 0]), 3145 + 12 * k), 0, .7), (sine(glide(.5, 240 - 20 * k, 96, .05)) * hit(.5, .001, .12), 0, .8))


@sound('katon.insei_otoshi.tenjou', ja='天井が灼けて軋む', en='The ceiling groans and glows', dist=48)
def _(k):
    s = 2.4
    t = T(s)
    rub = bp(saw(np.interp(t, [0, 1.2, s], [118, 96, 124]) * (1 + .03 * np.sin(2 * np.pi * 4.3 * t))), 260, 1700) * wobble(s, 9, .8, 3171) * swell(s, .7, 1.6, 2.5) * .8
    return drive(lp(rub + rockfall(s, np.interp(t, [0, 1.6, s], [6, 60, 16]), 3172), 3600) + crackle(s, 3173, 30) * .15, 1.4) * env(s, (0, 0), (.2, .7), (1.7, 1), (s, 0))


# ---------------------------------------------------------------- 大花火・三尺玉

def tama_pan(s, seed, size, late=.0):
    """夜空の割物: 乾いた破裂 → 胸を押す低音 → 山と空を渡る返り。爆発より短く締まり、上で鳴る"""
    t = T(s)
    snap = bp(noise(s, seed, .2), 500, 4200) * hit(s, .0005, .012 + .008 * size) * 2.2
    body = tvf(noise(s, seed + 1, .8), 120, 260 + 3400 * np.exp(-t / (.05 + .05 * size))) * hit(s, .0012, .10 + .12 * size, .01) * 2.4
    push = sine(glide(s, 168 - 40 * size, 52 - 12 * size, .05 + .03 * size)) * hit(s, .0012, .13 + .15 * size) * 1.4
    y = snap + body + push
    for i, (at, a) in enumerate(((.21, .30), (.39, .20), (.64, .13), (.98, .08))):  # 山びこ
        L = min(s - at, .9)
        if L > .1:
            y = mix(s, (y, 0, 1), (lp(noise(L, seed + 5 + i, .9), 900 - 150 * i) * hit(L, .012, .10 + .05 * i) * 2, at, a * (.6 + .5 * size)))
    return y


@sound('katon.sanjakudama.ki', ja='拍子木が夜を呼ぶ', en='Clappers call the night', var=2, dist=48)
def _(k):
    s = 1.1
    w = wood(s, 1180 + 30 * k, 3200 + 5 * k, .075) * 1.0 + wood(s, 1492 + 22 * k, 3203 + 5 * k, .06) * .6 + sine(glide(s, 640, 560, .01)) * hit(s, .0006, .045) * .55
    return reverb(drive(w + bp(noise(s, 3207 + k), 600, 2600) * hit(s, .0004, .010) * .8, 1.3), 1.5, .26)


@sound('katon.sanjakudama.maku', ja='夜の幕が下りる', en='The curtain of night falls', dist=64)
def _(k):
    s = 1.9
    t = T(s)
    cloth = tvf(noise(s, 3220, .8), 160, np.interp(t, [0, .25, .8, s], [600, 2600, 1500, 400]), res=3) * env(s, (0, 0), (.16, 1), (.7, .5), (s, 0), curve=1.4) * wobble(s, 13, .55, 3221) * 1.5
    y = cloth + sine(glide(s, 150, 74, .3)) * env(s, (0, 0), (.05, .8), (s, 0), curve=2) * .6
    for i, f in enumerate((1864, 2217, 2794, 3322)):  # 星が点く
        y = mix(s, (y, 0, 1), (bell(f, .9, 3225 + i, .28), .42 + .16 * i, .13))
    return reverb(drive(y, 1.4), 1.8, .3)


@sound('katon.sanjakudama.seri', ja='大筒がせり上がる', en='The great mortar rises', dist=80)
def _(k):
    s = 1.55
    t = T(s)
    up = np.clip(t / .66, 0, 1)
    earth = tvf(noise(s, 3240, 1.1), 90, 500 + 1500 * up) * env(s, (0, 0), (.01, .9), (.60, 1), (.72, .25), (s, 0)) * wobble(s, 21, .5, 3241) * 2.2
    stave = bp(saw(np.interp(t, [0, .62, s], [88, 142, 120]) * (1 + .03 * np.sin(2 * np.pi * 11 * t))), 240, 1900) * wobble(s, 27, .8, 3242) * env(s, (0, 0), (.05, .8), (.62, 1), (.70, 0), (s, 0)) * .8
    stop = drive(sine(glide(s, 190, 66, .05)) * hit(s, .001, .17) * 1.5 + wood(s, 330, 3244, .12) * .9 + metal(s, 420, 3245, .22, .5) * .35, 1.6)
    return reverb(drive(mix(s, (hp(earth, 70) + stave + rockfall(s, np.interp(t, [0, .1, .7, s], [40, 110, 60, 4]), 3243) * .55, 0, 1), (stop, .665, 1.2)), 1.8), 1.2, .16, hi=3600)


@sound('katon.sanjakudama.douka', ja='導火線を火が走る', en='The fuse burns down', dist=48)
def _(k):
    s = 1.25
    t = T(s)
    q = np.clip(t / .72, 0, 1)
    hiss = tvf(noise(s, 3260, .2), 900 + 500 * q, 4200 + 1800 * q, res=5) * wobble(s, 33, .75, 3261) * env(s, (0, 0), (.02, .8), (.68, 1), (.80, .35), (s, 0)) * .95
    strike = bp(noise(s, 3262, .4), 700, 3600) * hit(s, .0008, .035) * 1.4 + sine(glide(s, 520, 240, .03)) * hit(s, .001, .05) * .6
    roar = tvf(noise(s, 3263, 1.0), 150, 1300) * env(s, (0, 0), (.66, .1), (.86, 1), (s, .1)) * wobble(s, 14, .5, 3264) * 1.3
    return lp(drive(hiss * .8 + strike + roar + crackle(s, 3265, np.interp(t, [0, .7, s], [60, 150, 30]), body=1.2) * .8, 1.7), 5200)


@sound('katon.sanjakudama.don', ja='大筒が火を噴く', en='The great mortar fires', dist=200)
def _(k):
    s = 4.2
    t = T(s)
    tube = bp(noise(s, 3280, .6), 110, 620) * hit(s, .0012, .16) * 2.4 + sine(glide(s, 132, 58, .06)) * hit(s, .001, .34) * 1.9 + sine(glide(s, 264, 118, .05)) * hit(s, .001, .15) * .8  # 筒の胴鳴り
    crack = bp(noise(s, 3281, .2), 700, 4800) * hit(s, .0004, .018) * 2.2
    gas = tvf(noise(s, 3282, .8), 200, np.interp(t, [0, .08, .5, s], [5200, 3000, 1100, 300])) * env(s, (0, 0), (.006, 1), (.25, .42), (1.3, .10), (s, 0), curve=1.4) * 1.5
    far = lp(noise(s, 3283, 1.5), 260) * env(s, (0, 0), (.18, 1), (1.2, .45), (s, 0), curve=1.5) * wobble(s, 7, .6, 3284) * 2.4
    return reverb(drive(squash(tube + crack + gas, .8) * 1.3 + far, 1.9) + rockfall(s, np.interp(t, [0, .15, .4, 1.5, s], [0, 40, 60, 8, 0]), 3285) * .22, 2.2, .20, hi=3600)


@sound('katon.sanjakudama.pon', ja='次の玉が上がる', en='Another shell goes up', var=2, dist=160)
def _(k):
    s = 1.7
    t = T(s)
    q = 3300 + 11 * k
    pop = sine(glide(s, 210 - 14 * k, 84, .045)) * hit(s, .001, .16) * 1.6 + bp(noise(s, q, .5), 180, 1100) * hit(s, .001, .06) * 1.9 + bp(noise(s, q + 1, .2), 900, 4000) * hit(s, .0005, .010) * 1.4
    f = np.interp(t, [0, .10, .66, s], [700, 1150, 640, 600]) * (1 + .012 * np.sin(2 * np.pi * 21 * t))
    rise = (sine(f) * .20 + tvf(noise(s, q + 2, .3), f * .8, f * 2.2, res=8) * .8) * env(s, (0, 0), (.07, .8), (.60, .5), (.68, 0), (s, 0))
    return reverb(drive(pop + rise, 1.6), 1.7, .2)


@sound('katon.sanjakudama.fue', ja='玉が笛を引いて昇る', en='The shell whistles skyward', dist=200)
def _(k):
    s = 1.45
    t = T(s)
    q = np.clip(t / 1.12, 0, 1)
    f = (820 + 900 * np.sin(np.pi * np.clip(q * 1.05, 0, 1) * .62) - 420 * q ** 3) * (1 + (.006 + .02 * q) * np.sin(2 * np.pi * (15 + 9 * q) * t))
    tone = sine(f) * .55 + sine(f * 2.01) * .16 + saw(f) * .07
    air = tvf(noise(s, 3320, .3), f * .7, f * 2.0, res=9) * .9
    return reverb(drive((tone + air) * env(s, (0, 0), (.04, .55), (.35, 1), (.95, .5), (1.15, 0), (s, 0)) * (1 - .35 * q) + crackle(s, 3321, np.interp(t, [0, 1.1, s], [90, 50, 0])) * .4 * (1 - q), 1.3), 1.8, .26)


@sound('katon.sanjakudama.kiku', ja='菊が開く', en='A chrysanthemum blooms', dist=220)
def _(k):
    s = 3.0
    t = T(s)
    sizzle = lp(tvf(noise(s, 3340, .3), 900, np.interp(t, [0, .3, s], [2600, 5200, 1800])), 5600) * env(s, (0, 0), (.10, 0), (.40, .7), (1.2, .5), (s, 0)) * wobble(s, 25, .7, 3341) * .38
    return reverb(drive(tama_pan(s, 3342, .7) + sizzle, 1.7), 2.4, .22, hi=4200)


@sound('katon.sanjakudama.botan', ja='牡丹が開く', en='A peony blooms', dist=220)
def _(k):
    s = 2.4
    y = tama_pan(s, 3360, .6)
    for i, f in enumerate((523, 659, 784, 1047)):  # 色が変わる所で、ひと刷毛の余韻
        y = mix(s, (y, 0, 1), (bell(f * 2, 1.2, 3365 + i, .35), .50 + .05 * i, .10))
    return reverb(drive(y, 1.8), 2.2, .22, hi=4200)


@sound('katon.sanjakudama.yanagi', ja='柳が垂れる', en='A willow trails down', dist=220)
def _(k):
    s = 4.0
    t = T(s)
    fall = tvf(noise(s, 3380, .5), np.interp(t, [0, s], [900, 380]), np.interp(t, [0, .8, s], [4600, 3400, 1000])) * env(s, (0, 0), (.2, 0), (.9, .9), (2.4, .55), (s, 0)) * wobble(s, 11, .6, 3381) * .62
    return reverb(drive(tama_pan(s, 3382, .8) + fall + crackle(s, 3383, np.interp(t, [0, .5, 1.6, s], [0, 40, 60, 5])) * .35, 1.6), 2.6, .24, hi=4000)


@sound('katon.sanjakudama.cho', ja='光の蝶が羽ばたく', en='A butterfly of light takes wing', dist=220)
def _(k):
    s = 2.6
    y = tama_pan(s, 3400, .5)
    for i, at in enumerate((.12, .23)):  # 小玉二つ
        y = mix(s, (y, 0, 1), (tama_pan(1.0, 3410 + 9 * i, .2), at, .55))
    for i in range(4):  # 羽音
        y = mix(s, (y, 0, 1), (tvf(noise(.34, 3430 + i, .7), 200, 1500) * swell(.34, .4, 1.4, 1.6), .62 + .26 * i, .8 - .12 * i))
    for i, f in enumerate((1175, 1397, 1760, 1568, 2093)):
        y = mix(s, (y, 0, 1), (bell(f, 1.0, 3440 + i, .3), .60 + .13 * i, .11))
    return reverb(drive(y, 1.6), 2.4, .24, hi=4600)


@sound('katon.sanjakudama.sanjaku', ja='正三尺玉が空を割る', en='The three-shaku shell splits the sky', dist=300)
def _(k):
    s = 7.0
    t = T(s)
    first = tama_pan(s, 3460, 1.5)
    wave = mix(s, (tama_pan(3.0, 3470, 1.2), .26, .55))
    boom = drive(sine(glide(s, 112, 40, .16)) * hit(s, .002, .55, .05) * 1.5 + sine(glide(s, 224, 92, .12)) * hit(s, .002, .26) * .8, 1.6)
    roll = tvf(noise(s, 3480, 1.1), 130, np.interp(t, [0, .4, 1.8, s], [2200, 1300, 700, 300]), res=3) * env(s, (0, 0), (.15, 1), (1.3, .6), (3.6, .2), (s, 0)) * wobble(s, 7, .55, 3481) * 1.5
    split = lp(grains(s, np.interp(t, [0, 1.0, 1.35, 2.0, 2.7, s], [0, 0, 420, 300, 60, 0]), 3482, 900, 5200, (.001, .007), (.3, 1.0)), 5400) * .85  # 先割れ
    pops = grains(s, np.interp(t, [0, 1.0, 1.4, 2.2, s], [0, 0, 90, 50, 0]), 3483, 280, 1100, (.005, .02), (.3, 1.0)) * .8
    rain = tvf(noise(s, 3484, .5), np.interp(t, [0, s], [800, 400]), np.interp(t, [0, 2, s], [4200, 3600, 1100])) * env(s, (0, 0), (1.2, 0), (2.2, .8), (4.6, .4), (s, 0)) * wobble(s, 10, .6, 3485) * .5
    return reverb(drive(squash(first + wave + boom, .8) * 1.25 + roll, 1.8) + split + pops + rain, 2.8, .22, hi=4400)


@sound('katon.sanjakudama.ochiru', ja='火の雨とともに落ちる', en='Falls with the rain of fire', var=2, dist=48)
def _(k):
    s = 1.1
    q = 3500 + 9 * k
    y = thump(s, 190 - 16 * k, 62, .05, .13) * 1.0 + smack(s, q, 300, 2200, .03, 1.8) * .7 + tvf(noise(s, q + 1, .9), 180, 1500) * hit(s, .004, .16) * 1.0
    return drive(y + crackle(s, q + 2, np.interp(T(s), [0, .05, .4, s], [0, 130, 60, 4])) * .5, 1.5)


@sound('katon.sanjakudama.tsuke', ja='附けが鳴る', en='Kabuki clappers rattle', dist=48)
def _(k):
    s = .8
    a = wood(s, 720, 3520, .055) + bp(noise(s, 3521), 500, 2600) * hit(s, .0004, .014) * 1.2 + sine(glide(s, 330, 240, .02)) * hit(s, .001, .05) * .7
    return reverb(drive(mix(s, (a, 0, .8), (a, .085, 1.0)), 1.6), .9, .16)


@sound('katon.sanjakudama.kimari', ja='見得が決まる', en='The pose is struck', dist=48)
def _(k):
    """バッタリ: 附け二つと、大太鼓のひと打ち"""
    s = 2.0
    a = wood(.6, 690, 3530, .06) + bp(noise(.6, 3531), 480, 2600) * hit(.6, .0004, .016) * 1.3 + sine(glide(.6, 330, 230, .02)) * hit(.6, .001, .06) * .8
    d = sine(glide(1.6, 152, 82, .06)) * hit(1.6, .001, .36) * 1.4 + bp(noise(1.6, 3532, .4), 260, 1700) * hit(1.6, .0008, .03) * 1.4
    return reverb(drive(mix(s, (a, 0, .95), (a, .17, 1.35), (d, .17, .42)), 1.5), 1.6, .2)


@sound('katon.sanjakudama.chiru', ja='筒の箍がはじける', en='The mortar falls apart', dist=64)
def _(k):
    s = 2.2
    t = T(s)
    ping = mix(s, (metal(1.0, 610, 3540, .3, .9), 0, .6), (metal(1.0, 540, 3541, .3, .9), .11, .5), (metal(1.0, 690, 3542, .3, .9), .22, .45))
    y = ping + bp(saw(np.interp(t, [0, 1.2, s], [120, 86, 80]) * (1 + .03 * np.sin(2 * np.pi * 7 * t))), 220, 1500) * wobble(s, 14, .8, 3543) * env(s, (0, 0), (.1, .5), (1.0, .8), (1.3, 0), (s, 0)) * .6
    for i in range(7):  # 板が一枚ずつ倒れる
        y = mix(s, (y, 0, 1), (wood(.5, 250 + 31 * (i * 3 % 5), 3550 + i, .09) + thump(.5, 170 - 6 * i, 70, .04, .09) * .7, 1.18 + .075 * i + .02 * (i % 2), .75))
    return reverb(drive(y, 1.5), 1.2, .16)


# ---------------------------------------------------------------- 万灯・一息

@sound('katon.mandoue.tomosu', ja='灯が灯を呼ぶ', en='One flame lights another', dist=32)
def _(k):
    """指の火が芯に移る → 手燭を置く → 近くの灯がぽ、ぽ、ぽ、とともる"""
    s = 2.4
    t = T(s)
    y = tvf(noise(s, 3600, .7), 260, np.interp(t, [0, .05, .3, s], [1200, 3800, 1500, 700])) * env(s, (0, 0), (.004, 1), (.16, .5), (.5, .12), (s, 0)) * 1.3
    y += sine(glide(s, 420, 250, .03)) * hit(s, .001, .05) * .5
    y = mix(s, (y, 0, 1), (thump(.5, 210, 120, .03, .07) * .6 + metal(.5, 760, 3601, .12, .4) * .25, .82, 1))
    for i in range(16):
        at = .98 + 1.25 * (i / 16) ** .8
        p = tvf(noise(.22, 3610 + i, .8), 300, 2600 - 60 * i) * swell(.22, .10, 1, 2) + sine(glide(.22, 520 + 37 * (i * 5 % 7), 330, .02)) * hit(.22, .002, .035) * .7
        y = mix(s, (y, 0, 1), (p, at, .60 - .022 * i))
    return reverb(drive(y, 1.4), 1.2, .2)


@sound('katon.mandoue.yura', ja='千の灯が揺れる', en='A thousand flames waver', loop=True, dist=32)
def _(k):
    s = 4.0
    t = T(s)
    x = tvf(noise(s, 3640, 1.1), 180, 720 + 260 * np.sin(2 * np.pi * .5 * t)) * wobble(s, 9, .45, 3641) * 1.2
    x += bp(noise(s, 3642, .4), 1500, 3600) * wobble(s, 15, .7, 3643) * .22
    x += (sine(196, s) * .10 + sine(294, s) * .07 + sine(392, s) * .05) * (.7 + .3 * np.sin(2 * np.pi * .75 * t))
    return loop(drive(x + crackle(s, 3644, 14) * .35, 1.2), .5)


@sound('katon.mandoue.fuku', ja='ひと息で万の灯が消える', en='One breath, and every flame dies', dist=64)
def _(k):
    """ふっ → 灯が内から外へ消えていく → 何も鳴らない"""
    s = 1.6
    t = T(s)
    lip = bp(noise(s, 3660, .3), 700, 3400) * env(s, (0, 0), (.006, 1), (.07, .85), (.20, 0), (s, 0)) * 1.5 + tvf(noise(s, 3661, .9), 180, 900) * env(s, (0, 0), (.008, 1), (.16, .4), (.26, 0), (s, 0)) * 1.4
    wave = tvf(noise(s, 3662, .7), np.interp(t, [0, .5, s], [500, 220, 150]), np.interp(t, [0, .10, .5, s], [900, 3600, 1300, 300])) * env(s, (0, 0), (.06, .2), (.18, 1), (.46, .25), (.62, 0), (s, 0)) * wobble(s, 38, .75, 3663) * 1.6
    puffs = grains(s, np.interp(t, [0, .06, .22, .55, .7, s], [0, 60, 190, 60, 0, 0]), 3664, 280, 1500, (.004, .014), (.3, 1)) * .9
    wick = lp(tvf(noise(s, 3665, .2), 1800, 4200), 5000) * env(s, (0, 0), (.4, 0), (.6, .16), (1.2, .05), (s, 0))
    return reverb(lp(drive(lip * 1.2 + wave * 1.3 + puffs, 1.5), 3600) + wick * .6, 1.6, .16)


@sound('katon.mandoue.hari', ja='火が針になって並ぶ', en='The flames rise as needles', dist=64)
def _(k):
    s = 1.3
    t = T(s)
    y = lp(grains(s, np.interp(t, [0, .05, .4, .62, s], [0, 60, 260, 40, 0]), 3680, 1500, 4400, (.004, .02), (.2, 1)), 5200) * .5
    y += tvf(noise(s, 3681, .5), np.interp(t, [0, .5, s], [240, 900, 500]), np.interp(t, [0, .5, s], [900, 3200, 800]), res=5) * env(s, (0, 0), (.004, .3), (.5, 1), (.58, .15), (s, 0)) * .8
    for i, f in enumerate((740, 988, 1109, 1480, 1976)):
        y = mix(s, (y, 0, 1), (metal(.9, f, 3685 + i, .30, .35) * .6 + bell(f, .9, 3690 + i, .3) * .5, .06 + .085 * i, .26))
    return reverb(drive(y, 1.4), 1.8, .28)


@sound('katon.mandoue.nuu', ja='金の針が縫い止める', en='Golden needles stitch', dist=64)
def _(k):
    """しゅっ・とんとんとん（運針）→ 糸が張る"""
    s = 1.5
    t = T(s)
    y = np.zeros_like(t)
    for i in range(22):
        at = .004 + .48 * (i / 22) ** .95
        q = 3700 + 3 * i
        fly = tvf(noise(.12, q, .3), 900, 3800 - 40 * i, res=4) * swell(.12, .6, 1.5, 3) * .7
        hitn = sine(glide(.10, 560 - 9 * (i * 7 % 11), 300, .012)) * hit(.10, .0008, .022) + bp(noise(.10, q + 1, .3), 900, 3600) * hit(.10, .0004, .007) * 1.1
        y = mix(s, (y, 0, 1), (fly, max(0, at - .07), .55), (hitn, at, .85))
    ten = bp(saw(np.interp(t, [0, .52, .74, s], [180, 200, 330, 326]) * (1 + .004 * np.sin(2 * np.pi * 23 * t))), 300, 2400) * env(s, (0, 0), (.48, 0), (.56, .7), (.74, 1), (.95, .2), (s, 0)) * .7
    pin = koto(660, .9, 3770) * .8
    return reverb(drive(mix(s, (y + ten, 0, 1), (pin, .60, .8)), 1.6), 1.1, .16)


@sound('katon.mandoue.moeru', ja='縫い目から火が噴く', en='The stitches burst into flame', var=2, dist=64)
def _(k):
    s = 2.0
    q = 3800 + 20 * k
    t = T(s)
    run = lp(crackle(s, q, np.interp(t, [0, .10, .14, s], [240, 420, 30, 5]), body=1.1), 5200) * .6
    puff = tvf(noise(s, q + 2, .9), 150, np.interp(t, [0, .06, .10, .35, s], [600, 900, 5200, 1900, 350])) * env(s, (0, .2), (.07, .4), (.09, 1), (.4, .5), (s, 0), curve=1.2) * wobble(s, 23, .5, q + 3) * 1.8
    body = sine(glide(s, 168, 74, .08)) * np.roll(hit(s, .002, .20), int(.08 * len(t) / s)) * 1.3
    return reverb(drive(run + puff + body, 1.9), 1.3, .15, hi=3600)


@sound('katon.mandoue.kesu', ja='最後の灯をつまむ', en='The last flame is pinched out', dist=16)
def _(k):
    s = .9
    y = smack(s, 3840, 500, 2600, .012, 1.4) * .7 + sine(glide(s, 480, 300, .02)) * hit(s, .001, .03) * .5
    y = y + lp(tvf(noise(s, 3841, .2), 1400, 4300), 5000) * env(s, (0, 0), (.02, 0), (.05, .7), (.22, .3), (.6, 0), (s, 0)) * .6 + tvf(noise(s, 3842, .8), 300, 900) * env(s, (0, 0), (.02, 0), (.06, .5), (.3, 0), (s, 0)) * .6
    return reverb(drive(y, 1.3), .9, .2)


# ---------------------------------------------------------------- 煙管・紫煙の輪

@sound('katon.kiseru.mawasu', ja='大煙管を回す', en='The great pipe twirls', dist=24)
def _(k):
    s = 1.0
    t = T(s)
    y = metal(s, 980, 3900, .22, .5) * hit(s, .001, .22) * .35
    for i in range(4):  # 風を切る四回り。だんだん速い
        w = .20 - .025 * i
        y = mix(s, (y, 0, 1), (tvf(noise(w + .06, 3902 + i, .5), 260 + 60 * i, 1500 + 500 * i, res=6) * swell(w + .06, .5, 2, 2), [.0, .16, .29, .40][i], .8 + .12 * i))
    grip = smack(.2, 3910, 300, 1900, .016) * .8 + wood(.2, 640, 3911, .03) * .5
    return reverb(drive(mix(s, (y, 0, 1), (grip, .54, .9)), 1.5), .7, .12)


@sound('katon.kiseru.suu', ja='一服つける', en='A long draw on the pipe', dist=16)
def _(k):
    s = .75
    t = T(s)
    air = tvf(noise(s, 3920, .5), np.interp(t, [0, .4, s], [500, 1100, 700]), np.interp(t, [0, .4, s], [1500, 3600, 1600]), res=4) * env(s, (0, 0), (.004, .3), (.38, 1), (.46, 0), (s, 0)) * .9
    return lp(drive(air + crackle(s, 3921, np.interp(t, [0, .1, .4, .5, s], [10, 90, 170, 10, 0]), body=1.4) * .6 + tvf(noise(s, 3922, 1), 200, 800) * env(s, (0, 0), (.4, .7), (.5, .1), (s, 0)) * 1.0, 1.4), 3400)


@sound('katon.kiseru.wa', ja='煙の輪を吐く', en='A smoke ring puffs out', var=3, dist=32)
def _(k):
    """ぽっ、と唇が鳴り、輪が唸りながら離れていく"""
    s = 1.1
    t = T(s)
    q = 3930 + 10 * k
    f = [196, 233, 277][k]
    lip = sine(glide(s, f * 2.6, f * 1.2, .03)) * hit(s, .001, .06) * 1.3 + bp(noise(s, q, .4), 500, 2800) * hit(s, .0008, .020) * 1.0
    ring = (sine(f * (1 + .02 * np.sin(2 * np.pi * 9 * t))) * .5 + tvf(noise(s, q + 1, .8), f * 1.4, f * 5, res=9) * 1.1) * env(s, (0, 0), (.05, .9), (.4, .6), (s, 0)) * (.7 + .3 * np.sin(2 * np.pi * 13 * t))
    puff = tvf(noise(s, q + 2, .6), 400, np.interp(t, [0, .1, s], [3800, 2200, 600])) * env(s, (0, 0), (.01, 1), (.12, .35), (.5, 0), (s, 0)) * .8
    return reverb(drive(lip + ring + puff, 1.5), 1.1, .18)


@sound('katon.kiseru.shimaru', ja='煙の輪が締まる', en='The smoke ring tightens', var=3, dist=32)
def _(k):
    s = .8
    t = T(s)
    q = 3960 + 10 * k
    sq = bp(saw(np.interp(t, [0, .16, s], [150, 330 + 30 * k, 300]) * (1 + .02 * np.sin(2 * np.pi * 31 * t))), 300, 2200) * env(s, (0, 0), (.02, .5), (.15, 1), (.20, .2), (s, 0)) * wobble(s, 40, .7, q) * .6
    y = tvf(noise(s, q + 1, .7), 300, np.interp(t, [0, .15, s], [900, 3400, 700])) * swell(s, .18, 1.6, 2.4) * .9 + sq
    return reverb(drive(mix(s, (y, 0, 1), (thump(.4, 330 + 30 * k, 170, .03, .045) * .7 + smack(.4, q + 2, 400, 2600, .02) * 1.2, .14, .8)), 1.5), .8, .12)


@sound('katon.kiseru.kan', ja='雁首を「カン」と打つ', en='The pipe bowl strikes: clang', dist=48)
def _(k):
    s = 1.8
    y = metal(s, 1240, 3990, .42, .8) * 1.0 + metal(s, 830, 3991, .26, .6) * .5 + wood(s, 520, 3992, .05) * .9 + bp(noise(s, 3993, .3), 700, 4200) * hit(s, .0004, .012) * 1.4 + sine(glide(s, 360, 230, .02)) * hit(s, .001, .06) * .8
    ko = mix(s, (sine(glide(.3, 700, 420, .02)) * hit(.3, .001, .03) * .6 + crackle(.3, 3994, 60) * .4, .26, .7))  # 火種が落ちる
    return reverb(drive(y, 1.4) + ko, 1.8, .24)


@sound('katon.kiseru.hashiru', ja='火種が煙を伝って走る', en='An ember races along the smoke', dist=48)
def _(k):
    s = .95
    t = T(s)
    q = np.clip(t / .7, 0, 1)
    y = tvf(noise(s, 4000, .3), 700 + 700 * q, 3000 + 2200 * q, res=5) * wobble(s, 37, .7, 4001) * env(s, (0, 0), (.004, .6), (.6, 1), (.74, 0), (s, 0)) * .9
    y += tvf(noise(s, 4002, .9), 180, 500 + 900 * q) * env(s, (0, 0), (.02, .5), (.66, 1), (.78, 0), (s, 0)) * 1.0
    return lp(drive(y + crackle(s, 4003, np.interp(t, [0, .7, .76, s], [120, 260, 20, 0]), body=1.2) * .8, 1.6), 5400)


@sound('katon.kiseru.moeru', ja='煙の輪が内から燃える', en='The smoke rings burn from within', var=2, dist=64)
def _(k):
    s = 2.1
    q = 4020 + 40 * k
    t = T(s)
    y = tvf(noise(s, q, .9), 150, np.interp(t, [0, .05, .35, 1.0, s], [900, 4600, 2600, 1100, 300])) * env(s, (0, 0), (.006, .8), (.25, 1), (.7, .4), (s, 0), curve=1.2) * wobble(s, 21, .5, q + 1) * 1.5
    for i in range(3):  # 足、胴、首
        p = sine(glide(.7, 200 + 34 * i, 84 + 12 * i, .05)) * hit(.7, .0015, .15) * 1.4 + tvf(noise(.7, q + 5 + i, .7), 200, 5200) * hit(.7, .001, .07) * 1.5
        y = mix(s, (y, 0, 1), (p, .0 + .10 * i, .8 + .15 * i))
    return reverb(drive(y, 1.9) + crackle(s, q + 9, np.interp(t, [0, .2, .8, s], [40, 130, 50, 0])) * .4, 1.3, .16, hi=3800)


# ---------------------------------------------------------------- 陽炎斬り

@sound('katon.kagerou_giri.yuragi', ja='輪郭が陽炎に揺らぐ', en='The air shimmers with heat', dist=24)
def _(k):
    s = .8
    t = T(s)
    y = tvf(noise(s, 4100, .8), 300, np.interp(t, [0, .2, s], [700, 2600, 600]), res=7) * wobble(s, 19, .7, 4101) * env(s, (0, 0), (.004, .5), (.18, 1), (.24, .2), (s, 0))
    y += (sine(330 * (1 + .012 * np.sin(2 * np.pi * 17 * t))) + sine(337 * (1 + .012 * np.sin(2 * np.pi * 13 * t)))) * .22 * swell(s, .22, 1.4, 2)
    return drive(mix(s, (y, 0, 1), (smack(.3, 4103, 400, 2400, .014) * .8 + sine(glide(.3, 420, 260, .02)) * hit(.3, .001, .04) * .5, .14, .7)), 1.5)


@sound('katon.kagerou_giri.nuke', ja='音もなく抜ける', en='Gone past, without a sound', dist=32)
def _(k):
    """すっ、と抜けた後に、鈴のような耳鳴りだけが残る"""
    s = 1.3
    t = T(s)
    cut = tvf(noise(s, 4110, .3), np.interp(t, [0, .10, s], [500, 1500, 900]), np.interp(t, [0, .05, .16, s], [1400, 4300, 2200, 900]), res=6) * env(s, (0, 0), (.004, .8), (.04, 1), (.13, 0), (s, 0)) * 1.3
    low = sine(glide(s, 260, 120, .05)) * hit(s, .002, .06) * .8
    ring = (sine(1480, s) * .5 + sine(1487, s) * .5) * env(s, (0, 0), (.10, 0), (.24, .20), (s, 0))
    return reverb(drive(cut + low, 1.5) + ring, 1.2, .16)


@sound('katon.kagerou_giri.yaku', ja='線が白く灼ける', en='The cut line sears white', dist=48)
def _(k):
    s = .7
    t = T(s)
    q = np.clip(t / .2, 0, 1)
    y = tvf(noise(s, 4120, .2), 700 + 900 * q, 2600 + 2400 * q, res=8) * env(s, (0, 0), (.003, .7), (.18, 1), (.24, .3), (s, 0)) * 1.0
    y += bp(saw(np.interp(t, [0, .2, s], [420, 980, 960])), 700, 3400) * env(s, (0, 0), (.02, .4), (.19, .9), (.25, .1), (s, 0)) * .35
    return lp(drive(y + crackle(s, 4121, np.interp(t, [0, .2, .3, s], [160, 320, 60, 0]), body=1.3) * .8 + sine(glide(s, 480, 300, .02)) * hit(s, .001, .04) * .5, 1.6), 5000)


@sound('katon.kagerou_giri.zure', ja='世界が線でずれる', en='The world slips along the cut', dist=48)
def _(k):
    s = 1.2
    t = T(s)
    slip = bp(saw(np.interp(t, [0, .05, .17, s], [240, 130, 176, 170]) * (1 + .03 * np.sin(2 * np.pi * 29 * t))), 220, 1900) * env(s, (0, 0), (.003, 1), (.06, .8), (.18, .15), (s, 0)) * 1.0
    glass = metal(s, 1130, 4130, .28, .7) * .55 + metal(s, 740, 4131, .20, .5) * .45
    return reverb(drive(slip + glass + bp(noise(s, 4132, .3), 600, 3600) * hit(s, .0005, .018) * 1.5 + sine(glide(s, 230, 118, .04)) * hit(s, .001, .10) * 1.0, 1.6), 1.0, .18)


@sound('katon.kagerou_giri.moeru', ja='遅れて線が火を噴く', en='The line bursts into flame', var=2, dist=64)
def _(k):
    s = 2.0
    q = 4140 + 20 * k
    t = T(s)
    slash = tvf(noise(s, q, .3), np.interp(t, [0, .12, s], [500, 1400, 800]), np.interp(t, [0, .03, .15, s], [2000, 5000, 2400, 800]), res=5) * env(s, (0, 0), (.002, 1), (.06, .9), (.18, 0), (s, 0)) * 1.1
    fire = tvf(noise(s, q + 1, .9), 160, np.interp(t, [0, .04, .4, s], [1400, 5000, 2000, 300])) * env(s, (0, 0), (.004, 1), (.22, .8), (.8, .3), (s, 0), curve=1.3) * wobble(s, 22, .5, q + 2) * 1.6
    body = sine(glide(s, 190, 78, .07)) * hit(s, .0015, .20) * 1.4
    return reverb(drive(slash + fire + body, 1.9) + crackle(s, q + 3, np.interp(t, [0, .3, 1, s], [90, 120, 40, 0])) * .4, 1.3, .16, hi=3800)


@sound('katon.kagerou_giri.harau', ja='指の火を払う', en='Fire is flicked from the fingers', dist=16)
def _(k):
    s = .7
    t = T(s)
    y = tvf(noise(s, 4180, .6), 350, np.interp(t, [0, .06, .16, s], [1200, 3600, 1300, 500]), res=5) * env(s, (0, 0), (.004, .6), (.06, 1), (.16, .1), (s, 0)) * 1.2
    return lp(drive(y + mix(s, (smack(.3, 4181, 500, 2600, .010) * .7 + sine(glide(.3, 520, 330, .02)) * hit(.3, .001, .03) * .5, .07, .8)) + crackle(s, 4182, np.interp(t, [0, .08, .3, s], [0, 110, 30, 0]), body=1.4) * .5, 1.4), 3400)


# ---------------------------------------------------------------- 吊り提灯

@sound('katon.tsuri_chouchin.tomosu', ja='指先に火をともす', en='A flame is lit on a fingertip', dist=16)
def _(k):
    s = .55
    t = T(s)
    y = tvf(noise(s, 4201, .7), 320, np.interp(t, [0, .03, .14, s], [900, 3000, 1300, 600]), res=4) * env(s, (0, 0), (.003, 1), (.06, .8), (.18, .15), (s, 0)) * 1.1
    fly = tvf(noise(s, 4202, .5), 500, np.interp(t, [0, .10, .22, s], [800, 1400, 2600, 1200]), res=6) * env(s, (0, 0), (.07, 0), (.16, .7), (.26, 0), (s, 0)) * .7
    return lp(drive(y + fly + smack(s, 4203, 500, 2800, .010) * .7 + sine(glide(s, 480, 320, .02)) * hit(s, .001, .04) * .6, 1.4), 3800)


@sound('katon.tsuri_chouchin.tsuru', ja='提灯がからりと伸びる', en='A paper lantern drops open', dist=24)
def _(k):
    """糸が張る → 竹ひごが上から順に、からららと伸びる → ぽっと灯る → 金具が小さく鳴る"""
    s = 1.3
    t = T(s)
    y = koto(740, .5, 4210) * .30
    layers = [(y, 0, 1)]
    for i in range(11):
        at = .06 + .018 * i + .0009 * i * i
        layers.append((wood(.12, 620 + 46 * i, 4212 + i, .012) * .7 + smack(.12, 4230 + i, 700, 3200, .008) * .6, at, .55 + .035 * i))
    paper = tvf(noise(s, 4245, .4), 700, 3400, res=3) * env(s, (0, 0), (.05, .1), (.22, .6), (.34, 0), (s, 0)) * .5
    pop = tvf(noise(s, 4246, .9), 180, np.interp(t, [0, .30, .36, .55, s], [400, 500, 2600, 900, 400])) * env(s, (0, 0), (.29, 0), (.32, 1), (.5, .3), (.9, 0), (s, 0)) * 1.0
    layers += [(paper, 0, 1), (pop, 0, 1), (sine(glide(.4, 330, 210, .05)) * hit(.4, .003, .09), .30, .7), (metal(.6, 1180, 4247, .10, .6), .40, .16)]
    return reverb(drive(mix(s, *layers), 1.5), .7, .10)


@sound('katon.tsuri_chouchin.akari', ja='提灯が夜風に揺れる', en='A lantern sways in the night breeze', loop=True, dist=12)
def _(k):
    s = 5.0
    t = T(s)
    f = tvf(noise(s, 4250, 1.0), 160, 900 + 260 * np.sin(2 * np.pi * 2 * t / s), res=2) * wobble(s, 7, .35, 4251) * .6
    paper = tvf(noise(s, 4252, .4), 900, 3000, res=3) * np.clip(np.sin(2 * np.pi * 3 * t / s) - .55, 0, 1) * .7
    y = f + paper + crackle(s, 4253, np.full(len(t), 3.0), body=1.3) * .35
    for at in (.9, 3.1):
        y += mix(s, (wood(.3, 410, 4254 + int(at), .05) * .5, at, .35))
    return loop(y, .5)


@sound('katon.tsuri_chouchin.kiru', ja='指が糸を切る', en='Fingers snip the thread', dist=32)
def _(k):
    """ちょきり。張った糸が順に、びん、と逃げる"""
    s = 1.0
    snip = metal(.4, 1760, 4260, .05, .8) * .5 + smack(.4, 4261, 900, 3800, .009) * 1.2 + sine(glide(.4, 640, 380, .015)) * hit(.4, .0008, .04) * .8
    y = mix(s, (snip * .7, 0, .7), (snip, .045, 1), (koto(988, .6, 4262), .06, .5), (koto(784, .6, 4263), .10, .4), (koto(1175, .5, 4264), .15, .3))
    return reverb(drive(y, 1.5), .7, .12)


@sound('katon.tsuri_chouchin.ochiru', ja='提灯が落ちる', en='A lantern comes down', dist=32)
def _(k):
    s = .9
    t = T(s)
    y = tvf(noise(s, 4270, .7), 260, np.interp(t, [0, .5, s], [700, 2600, 3000]), res=4) * wobble(s, 24, .5, 4271) * env(s, (0, 0), (.004, .5), (.45, 1), (.7, .4), (s, 0)) * 1.0
    tone = sine(np.interp(t, [0, .6, s], [620, 300, 250]) * (1 + .02 * np.sin(2 * np.pi * 11 * t))) * env(s, (0, 0), (.004, .6), (.5, .35), (s, 0)) * .35
    return drive(y + tone + mix(s, (koto(880, .5, 4272), 0, .5), (wood(.2, 520, 4273, .02), .01, .6)), 1.5)


@sound('katon.tsuri_chouchin.wareru', ja='提灯が割れて油が燃え広がる', en='The lantern bursts, spilling burning oil', var=2, dist=48)
def _(k):
    s = 1.9
    q = 4280 + 20 * k
    t = T(s)
    tear = tvf(noise(s, q, .2), 700, np.interp(t, [0, .05, .16, s], [4200, 3200, 1500, 800]), res=3) * env(s, (0, 0), (.0008, 1), (.05, .7), (.14, 0), (s, 0)) * wobble(s, 60, .6, q + 1) * 1.1
    fire = tvf(noise(s, q + 2, .9), 150, np.interp(t, [0, .05, .35, s], [900, 3400, 1500, 300])) * env(s, (0, 0), (.02, .8), (.12, 1), (.6, .35), (s, 0), curve=1.3) * wobble(s, 17, .5, q + 3) * 1.6
    splash = tvf(noise(s, q + 4, .5), 350, np.interp(t, [0, .1, .3, s], [2600, 1500, 700, 400]), res=6) * env(s, (0, 0), (.004, .7), (.10, .8), (.28, 0), (s, 0)) * .8
    body = sine(glide(s, 210, 92, .05)) * hit(s, .001, .13) * 1.3
    ribs = [(wood(.2, 480 + 130 * i, q + 5 + i, .02), .012 + .034 * i + .01 * (i % 2), .55 - .07 * i) for i in range(6)]
    return reverb(drive(tear + fire + splash + body + mix(s, *ribs), 1.8) + crackle(s, q + 12, np.interp(t, [0, .3, 1, s], [30, 90, 40, 0])) * .4, .9, .12, hi=3600)


@sound('katon.tsuri_chouchin.abura', ja='油の火が舐める', en='Burning oil laps at the ground', loop=True, dist=16)
def _(k):
    s = 3.0
    t = T(s)
    y = tvf(noise(s, 4320, .9), 150, 1300 + 350 * np.sin(2 * np.pi * 2 * t / s), res=2) * wobble(s, 10, .5, 4321)
    return loop(drive(y * 1.1 + crackle(s, 4322, np.full(len(t), 18.0), body=1.2) * .5, 1.4), .4)


# ---------------------------------------------------------------- 火縄回し

@sound('katon.hinawa.otosu', ja='袖から火縄が落ちる', en='Burning ropes slip from the sleeves', dist=24)
def _(k):
    s = .8
    t = T(s)
    slip = tvf(noise(s, 4401, .4), 500, np.interp(t, [0, .10, .2, s], [3400, 2000, 1100, 700]), res=3) * env(s, (0, 0), (.003, .8), (.10, 1), (.16, 0), (s, 0)) * .9
    hiss = tvf(noise(s, 4402, .8), 350, np.interp(t, [0, .14, .3, s], [900, 3000, 1500, 600]), res=4) * env(s, (0, 0), (.12, 0), (.17, 1), (.4, .3), (s, 0)) * .8
    knots = [(wood(.2, f, 4403 + i, .025), .04 + .045 * i, .8 - .1 * i) for i, f in enumerate((360, 300, 250))]
    return drive(slip + hiss + mix(s, *knots, (sine(glide(.3, 240, 150, .03)) * hit(.3, .001, .06), .14, .8)) + crackle(s, 4408, np.interp(t, [0, .14, .4, s], [0, 60, 20, 0])) * .4, 1.5)


@sound('katon.hinawa.mawasu', ja='火縄が風を切って回る', en='Fire ropes whirl', loop=True, dist=24)
def _(k):
    """二本が半周ずれて回る。近づく時に高く、行く時に低い"""
    P = 2 * np.pi / .82 / 20                  # 一周の秒
    s = P * 8
    t = T(s)
    y = np.zeros(len(t))
    for j, (ph, g) in enumerate(((0, 1), (.5, .85))):
        q = (t / P + ph) % 1
        near = np.exp(-(np.minimum(q, 1 - q) / .17) ** 2)
        dop = np.where(q < .5, -q * 2, (1 - q) * 2)          # 近づく(+) → 遠ざかる(-)
        y += tvf(noise(s, 4410 + j, .7), 240, 700 + 1500 * near + 500 * dop * near, res=5) * (.10 + near) * g
        y += sine(190 + 60 * near + 30 * dop) * near * .16 * g
    y += tvf(noise(s, 4414, .9), 200, np.full(len(t), 900.0), res=2) * wobble(s, 14, .5, 4415) * .30
    return loop(drive(y + crackle(s, 4416, np.full(len(t), 9.0)) * .3, 1.4), P * .5)


@sound('katon.hinawa.haji', ja='光の輪が飛び道具を払う', en='The ring of fire swats a shot aside', dist=32)
def _(k):
    s = .7
    y = smack(s, 4420, 600, 3600, .010) * 1.1 + wood(s, 540, 4421, .03) * .8 + sine(glide(s, 520, 260, .025)) * hit(s, .0008, .06) * .9
    y += tvf(noise(s, 4422, .6), 400, np.interp(T(s), [0, .04, .16, s], [2800, 3400, 1400, 600]), res=4) * hit(s, .001, .07) * .9
    return reverb(drive(y + crackle(s, 4423, np.interp(T(s), [0, .05, .3, s], [0, 110, 30, 0])) * .4, 1.6), .6, .10)


@sound('katon.hinawa.utsu', ja='火縄を打ち出す', en='A fire rope lashes out', dist=32)
def _(k):
    s = .9
    t = T(s)
    w = tvf(noise(s, 4430, .6), 300, np.interp(t, [0, .05, .15, s], [900, 3800, 1700, 600]), res=6) * env(s, (0, 0), (.004, .6), (.05, 1), (.2, .25), (s, 0)) * 1.3
    crack = mix(s, (smack(.3, 4431, 700, 3800, .007) * 1.2 + sine(glide(.3, 700, 300, .015)) * hit(.3, .0008, .04), .055, .9))
    return drive(w + crack + sine(glide(s, 260, 140, .05)) * hit(s, .002, .08) * .8 + crackle(s, 4432, np.interp(t, [0, .06, .3, s], [0, 70, 25, 0])) * .35, 1.6)


@sound('katon.hinawa.maku', ja='火縄が巻きついて燃え上がる', en='A fire rope coils tight and flares', var=2, dist=32)
def _(k):
    """しゅるるっ → ぎゅ → ぼっ"""
    s = 1.4
    q = 4440 + 20 * k
    t = T(s)
    coil = tvf(noise(s, q, .5), 450, np.interp(t, [0, .16, s], [1400, 3600, 900]), res=5) * env(s, (0, 0), (.004, .7), (.15, 1), (.2, 0), (s, 0)) * (.45 + .55 * (np.sin(2 * np.pi * np.interp(t, [0, .18, s], [0, 3.2, 14])) > -.2)) * 1.0
    squeeze = bp(saw(np.interp(t, [0, .16, .24, s], [150, 170, 250, 240]) * (1 + .04 * np.sin(2 * np.pi * 37 * t))), 260, 1700) * env(s, (0, 0), (.15, 0), (.17, 1), (.24, .5), (.28, 0), (s, 0)) * .6
    fire = tvf(noise(s, q + 1, .9), 170, np.interp(t, [0, .22, .27, .5, s], [300, 400, 4000, 1600, 300])) * env(s, (0, 0), (.21, 0), (.235, 1), (.5, .5), (s, 0), curve=1.3) * wobble(s, 20, .5, q + 2) * 1.5
    body = mix(s, (sine(glide(.6, 230, 105, .05)) * hit(.6, .0012, .11), .22, 1.2), (smack(.2, q + 3, 600, 3000, .008), 0, .9))
    return reverb(drive(coil + squeeze + fire + body, 1.7) + crackle(s, q + 4, np.interp(t, [0, .22, .4, s], [0, 80, 60, 0])) * .4, .8, .12, hi=3600)
