"""土遁"""
from dsp import *
from nksound import sound
from parts import bell, smack, thump, whoosh, wood


def crack(s, seed, size=1.0):
    """岩が割れて突き上がる: 硬い割れ音の束＋砂利＋低い突き上げ"""
    r = rng(seed)
    y = np.zeros(n(s))
    for i in range(5):
        at = 0 if i == 0 else r.uniform(.006, .11)
        f = np.array([190, 330, 545, 880, 1390, 2150]) * r.uniform(.8, 1.25) / size ** .5
        c = modes(.4, f, [.050, .042, .030, .020, .013, .009], r.uniform(.4, 1, 6), seed + i, bend=.12) + bp(noise(.4, seed + 10 + i), 500, 5200) * hit(.4, .0005, .014) * 1.6
        y += mix(s, (c, at, 1 if i == 0 else r.uniform(.3, .75)))
    up = sine(glide(s, 52, 105, .09)) * hit(s, .010, .11 * size) * 1.1
    grav = grains(s, np.interp(T(s), [0, .03, .25, s], [40, 420, 90, 0]), seed + 20, 260, 2600, (.002, .014)) * .55
    dust = tvf(noise(s, seed + 21, 1), 120, 900) * env(s, (0, 0), (.05, 1), (s, 0), curve=2) * .5
    return drive(y * .8 + up + grav + dust, 1.7)


@sound('doton.crack', ja='岩が突き出る', en='Rock erupts', var=4, dist=32)
def _(k):
    return crack(.9, 500 + 40 * k)


@sound('doton.iwayari.slam', ja='大地に掌を打つ', en='Palms strike the earth', dist=32)
def _(k):
    s = 1.1
    th = sine(glide(s, 105, 34, .06)) * hit(s, .001, .19) * 1.6
    sl = bp(noise(s, 700, .5), 180, 2400) * hit(s, .0006, .035) * 1.6
    return reverb(drive(th + sl + mix(s, (crack(.9, 710, 1.3), .03, .55)), 1.7), .9, .12, hi=2600)


@sound('doton.iwayari.pierce', ja='岩の槍が貫く', en='Stone spears pierce', var=4, dist=40)
def _(k):
    s = .85
    return mix(s, (crack(.8, 740 + 40 * k, .9), 0, 1), (tvf(noise(.25, 760 + k), 700, 4200) * swell(.25, .35), .0, .5))


@sound('doton.rumble', ja='地鳴り', en='Ground rumbles', var=2, dist=48)
def _(k):
    s = 2.6
    return drive(lp(noise(s, 900 + k, 1.8), 140) * wobble(s, 8, .6, 901 + k) * env(s, (0, 0), (.1, 1), (1.2, .7), (s, 0)) * 4 + grains(s, 50, 902 + k, 200, 1500, (.003, .02)) * env(s, (0, .3), (.5, 1), (s, 0)) * .5, 1.5)


@sound('doton.crumble', ja='岩が崩れる', en='Rock crumbles', var=3, dist=24)
def _(k):
    s = 1.2
    return grains(s, np.interp(T(s), [0, .1, .5, s], [160, 260, 90, 0]), 930 + k, 180, 2600, (.002, .02)) + lp(noise(s, 940 + k, 1.5), 260) * env(s, (0, 0), (.06, 1), (s, 0), curve=1.7) * 1.4


# ---------------------------------------------------------------- 石礫
def pebble(s, seed, base=820, tau=.030, amp=1.0):
    """丸石どうしの硬く短い「コッ」。石は倍音が整わず、すぐ止まる"""
    r = rng(seed)
    f = np.array([1, 1.62, 2.31, 3.48, 4.9]) * base * r.uniform(.94, 1.06, 5)
    return modes(s, f, [tau, tau * .7, tau * .5, tau * .3, tau * .2], [1, .7, .55, .35, .2], seed, bend=.05) * amp + bp(noise(s, seed + 5), 900, 5600) * hit(s, .0003, .006) * 1.1


@sound('doton.ishitsubute.rise', ja='石が浮き上がる', en='Stones leap from the ground', dist=20)
def _(k):
    s = .95
    y = mix(s, (thump(.4, 150, 62, .05, .10), 0, .9), (bp(noise(.3, 1201, .6), 260, 1900) * hit(.3, .001, .045), 0, 1.0))
    for i in range(6):
        y += mix(s, (pebble(.2, 1210 + i, 520 + 95 * i, .035), .035 + .042 * i, .55 - .04 * i))
    grit = grains(s, np.interp(T(s), [0, .05, .3, s], [120, 320, 90, 20]), 1230, 700, 4200, (.002, .010)) * .5
    lift = tvf(noise(s, 1231, .7), 200, np.interp(T(s), [0, .28, s], [500, 1900, 500])) * swell(s, .28, 1.4, 2.2) * .5
    return reverb(drive(y + grit + lift, 1.4), .5, .08)


@sound('doton.ishitsubute.flick', ja='石を弾く', en='Stone is flicked', var=4, dist=20)
def _(k):
    s = .34
    snap = pebble(s, 1260 + 11 * k, 690 + 40 * k, .022) + smack(s, 1261 + 11 * k, 420, 3600, .012) * .7
    return drive(snap + thump(s, 230, 110, .02, .035) * .7 + mix(s, (whoosh(.28, 1262 + 11 * k, 600, 3400, .22), .004, .55)), 1.5)


@sound('doton.ishitsubute.hit', ja='石つぶてが当たる', en='Stone pellet hits', var=4, dist=24)
def _(k):
    s = .5
    y = pebble(s, 1300 + 13 * k, 430 + 45 * k, .055, 1.4) + thump(s, 270, 140, .02, .045) * .5 + bp(noise(s, 1302 + 13 * k), 300, 1700) * hit(s, .0005, .024) * 1.3
    return drive(y + mix(s, (grains(.4, 130, 1303 + k, 700, 3200, (.002, .008)) * env(.4, (0, 1), (.4, 0)), .03, .32)), 1.6)


@sound('doton.ishitsubute.tap', ja='石が跳ねる', en='Stone skips', var=4, dist=18)
def _(k):
    s = .3
    return pebble(s, 1340 + 7 * k, 980 + 70 * k, .024) + thump(s, 320, 170, .015, .02) * .5 + mix(s, (grains(.22, 90, 1345 + k, 1200, 5200, (.002, .006)), .02, .35))


@sound('doton.ishitsubute.thud', ja='大きな石がめり込む', en='Heavy stone slams home', var=2, dist=32)
def _(k):
    s = .95
    y = thump(s, 190, 58, .05, .13) * 1.2 + crack(s, 1370 + 30 * k, .8) * .8 + pebble(s, 1371 + 30 * k, 340, .07, 1.0)
    y += mix(s, (pebble(.2, 1372 + k, 720, .02), .20, .35), (pebble(.2, 1373 + k, 800, .02), .31, .22), (pebble(.2, 1374 + k, 860, .02), .38, .14))
    return reverb(drive(y, 1.5), .5, .08)


# ---------------------------------------------------------------- 土壁
@sound('doton.tsuchikabe.rise', ja='土の壁がせり上がる', en='Earthen wall heaves up', dist=40)
def _(k):
    s = 1.7
    t = T(s)
    first = thump(s, 130, 44, .07, .16) * 1.1
    grind = tvf(noise(s, 1401, .8), 170, np.interp(t, [0, .10, .42, .7, s], [400, 1500, 2300, 700, 300])) * env(s, (0, 0), (.08, .8), (.40, 1), (.60, .35), (s, 0)) * wobble(s, 34, .55, 1402) * 1.5
    y = first + grind
    for i, at in enumerate((.02, .10, .17, .25, .33)):
        y += mix(s, (crack(.8, 1410 + 17 * i, 1.0 - .08 * i), at, .62))
    y += mix(s, (thump(.7, 170, 50, .06, .15) + bp(noise(.7, 1440), 260, 1900) * hit(.7, .001, .05) * 1.2, .42, 1.1))
    y += grains(s, np.interp(t, [0, .1, .45, .9, s], [120, 380, 300, 90, 0]), 1441, 400, 3400, (.002, .013)) * .6
    return reverb(drive(y, 1.6), .8, .11, hi=3600)


@sound('doton.tsuchikabe.roar', ja='鬼瓦が吼える', en='Demon tile bellows', dist=32)
def _(k):
    s = 1.05
    t = T(s)
    f0 = np.interp(t, [0, .10, .35, s], [74, 108, 92, 58])
    v = drive(saw(f0) * .7 + saw(f0 * 1.5) * .25, 2.4)
    mouth = bp(v, 260, 620) * 1.4 + bp(v, 900, 1500) * .8 + bp(v, 2200, 3000) * .35
    e = env(s, (0, 0), (.07, 1), (.35, .8), (s, 0), curve=1.5)
    wind = tvf(noise(s, 1461, .5), 380, np.interp(t, [0, .15, s], [900, 3200, 600])) * e
    return reverb(drive(mouth * e * wobble(s, 28, .35, 1462) + wind * .9 + grains(s, 90, 1463, 500, 2600, (.003, .012)) * e * .5, 1.5), .7, .14, hi=3200)


@sound('doton.tsuchikabe.fall', ja='土の壁が崩れ落ちる', en='Earthen wall collapses', dist=36)
def _(k):
    s = 1.9
    t = T(s)
    y = lp(noise(s, 1480, 1.3), 420) * env(s, (0, 0), (.10, 1), (.5, .6), (s, 0), curve=1.6) * 1.5
    for i, at in enumerate((.0, .13, .22, .38, .55, .78)):
        y += mix(s, (crack(.7, 1490 + 13 * i, 1.25), at, .6 - .06 * i))
    return drive(y + grains(s, np.interp(t, [0, .2, .8, s], [140, 420, 160, 0]), 1489, 260, 3000, (.002, .018)) * .8, 1.5)


# ---------------------------------------------------------------- 岩拳
@sound('doton.ganken.rise', ja='岩の腕が地を割る', en='Stone arm breaks ground', dist=32)
def _(k):
    s = .8
    pre = grains(s, np.interp(T(s), [0, .09, .16, s], [260, 420, 60, 0]), 1501, 500, 3400, (.002, .010)) * .6
    push = tvf(noise(s, 1502, .7), 200, np.interp(T(s), [0, .16, .3, s], [500, 2600, 700, 300])) * swell(s, .16, 1.6, 2.4)
    return drive(pre + push + mix(s, (crack(.7, 1503, 1.1), .09, .9), (thump(.4, 150, 60, .05, .10), .09, .8)), 1.6)


@sound('doton.ganken.hit', ja='岩の拳がめり込む', en='Stone fist lands', var=3, dist=40)
def _(k):
    s = 1.25
    y = thump(s, 210, 46, .055, .19, 2.8) * 1.4 + smack(s, 1520 + 9 * k, 320, 3200, .022, 3.4) * 1.2
    y += modes(s, np.array([240, 410, 655, 980, 1510, 2300]), [.09, .07, .05, .035, .02, .012], [1, .8, .6, .45, .3, .2], 1521 + 9 * k, bend=.12) * .9
    y += mix(s, (crack(.9, 1522 + 9 * k, .9), .012, .8), (grains(.9, np.interp(T(.9), [0, .1, .9], [380, 200, 0]), 1523 + 9 * k, 400, 3800, (.002, .014)), .05, .7))
    return reverb(drive(y, 1.8), .8, .12, hi=3400)


@sound('doton.ganken.swing', ja='岩の拳が空を切る', en='Stone fist swings wide', dist=28)
def _(k):
    s = .75
    return drive(whoosh(s, 1540, 220, 1700, .2) * 1.2 + thump(s, 140, 60, .06, .12) * .6 + grains(s, np.interp(T(s), [0, .1, s], [60, 160, 0]), 1541, 500, 2800, (.002, .012)) * .5, 1.4)


# ---------------------------------------------------------------- 土竜潜り
def dig(s, seed, amp=1.0):
    """土を一掻きする「ザッ」: 湿った土の擦れ＋こぼれる小石"""
    return (tvf(noise(s, seed, .5), 240, np.interp(T(s), [0, .05, s], [900, 2600, 500]), slope=18) * swell(s, .22, 1.2, 2.2) * 1.3
            + grains(s, np.interp(T(s), [0, .05, s], [120, 380, 20]), seed + 1, 500, 3600, (.002, .012)) * .8) * amp


@sound('doton.moguri.dive', ja='土の中へ飛び込む', en='Dives into the earth', dist=28)
def _(k):
    s = 1.35
    claws = mix(s, *[(pebble(.2, 3000 + i, 420 + 70 * i, .035), .02 + .035 * i, .5) for i in range(4)])
    leap = whoosh(.42, 3010, 260, 1500, .7, .7, .3)
    plunge = mix(s, (thump(.6, 150, 44, .05, .16), .30, 1.5), (bp(noise(.4, 3011, .7), 220, 1900) * hit(.4, .001, .07), .30, 1.4), (dig(.45, 3012), .30, 1.0), (dig(.4, 3014), .52, .6))
    fall = grains(s, np.interp(T(s), [0, .32, .42, .8, s], [0, 0, 340, 90, 0]), 3016, 350, 3200, (.002, .014)) * .55
    return drive(claws + mix(s, (leap, 0, .7)) + plunge + fall, 1.6)


@sound('doton.moguri.loop', ja='土の下を何かが走る', en='Something tunnels below', loop=True, dist=26)
def _(k):
    s = 3.6
    roll = tvf(noise(s, 3030, .9), 130, 520, slope=18, res=5) * wobble(s, 7, .5, 3031) * 1.2
    scoops = mix(s, *[(dig(.42, 3040 + 3 * i, .75 + .2 * (i % 2)), .45 * i, 1) for i in range(8)])
    paws = mix(s, *[(thump(.2, 125, 66, .03, .05), .05 + .45 * i, .55) for i in range(8)])
    return loop(drive(roll + scoops + paws, 1.4), .4)


@sound('doton.moguri.trip', ja='足元の土が跳ね上がる', en='Ground bucks underfoot', var=3, dist=24)
def _(k):
    s = .7
    return drive(mix(s, (thump(.4, 170, 60, .04, .09), 0, 1.2), (lp(dig(.4, 3070 + 5 * k), 4200), 0, 1.0), (crack(.5, 3080 + 40 * k, 1.2), .01, .5)), 1.5)


@sound('doton.moguri.burst', ja='土竜の手が地を突き破る', en='Mole claw bursts from the earth', dist=44)
def _(k):
    s = 1.9
    blow = mix(s, (crack(1.1, 3101, 1.5), .012, 1.0), (thump(.8, 165, 38, .05, .24), .012, 1.5), (bp(noise(.5, 3150, .6), 260, 2800) * hit(.5, .0008, .10), .012, 1.3))
    lift = whoosh(.55, 3151, 300, 1700, .3, .7, .35)
    rain = grains(s, np.interp(T(s), [0, .15, .6, 1.2, s], [0, 180, 240, 70, 0]), 3152, 240, 3400, (.002, .018)) * .6
    crumble = mix(s, *[(pebble(.25, 3160 + i, 260 + 60 * (i % 4), .05), .72 + .07 * i, .42 - .03 * i) for i in range(9)])
    return reverb(drive(mix(s, (lift, .01, .7)) + blow + rain + crumble, 1.7), .8, .10, hi=3200)


# ---------------------------------------------------------------- 泥沼
def glop(s, f0, f1, seed, wet=1.0):
    """泥の泡がごぽりと弾ける。粘って上がり、口が開く時だけ湿った音が立つ"""
    t = T(s)
    up = f0 + (f1 - f0) * (t / s) ** 2.2
    b = np.sin(2 * np.pi * np.cumsum(up) / 48000) * swell(s, .72, 1.5, 2.4)
    b2 = np.sin(2 * np.pi * np.cumsum(up * 2.03) / 48000) * swell(s, .78, 2.2, 3) * .35
    pop = bp(noise(s, seed), 500, 2600) * env(s, (0, 0), (s * .70, 0), (s * .76, 1), (s, 0)) * .5 * wet
    return b + b2 + pop


def glops(s, rate, seed, lo=90, hi=330):
    r = rng(seed)
    return mix(s, *[(glop(d, f, f * r.uniform(1.5, 2.4), seed + 7 * i), r.uniform(0, s - d), r.uniform(.35, 1)) for i in range(int(s * rate)) for d, f in [(r.uniform(.09, .26), r.uniform(lo, hi))]])


def squelch(s, seed, lo=220, hi=1700):
    """ぬかるみを掴む・引き抜く音"""
    return tvf(noise(s, seed, .5), lo, np.interp(T(s), [0, s * .4, s], [hi * .4, hi, hi * .35]), slope=14, res=12) * swell(s, .4, 1.4, 1.8) * (1 + .7 * np.sin(2 * np.pi * np.cumsum(np.interp(T(s), [0, s], [22, 46])) / 48000)) * .8


@sound('doton.doronuma.cast', ja='掌の下で土が溶ける', en='Earth melts under the palms', dist=28)
def _(k):
    s = 1.0
    return drive(mix(s, (thump(.5, 130, 48, .05, .13), 0, 1.3), (smack(.2, 3200, 300, 2200, .025), 0, 1.0), (squelch(.6, 3201), .05, 1.2), (slap(.6, 3206), 0, 1.3), (glop(.18, 150, 330, 3202), .22, .7), (glop(.15, 210, 460, 3203), .42, .55), (glop(.13, 260, 560, 3204), .60, .45)), 1.5)


@sound('doton.doronuma.open', ja='地面が泥の渦に呑まれる', en='Ground sinks into a mud whirl', dist=44)
def _(k):
    s = 2.2
    sink = sine(glide(s, 120, 46, .5)) * env(s, (0, 0), (.06, 1), (.9, .4), (s, 0)) * .55
    pour = tvf(noise(s, 3210, .8), 170, np.interp(T(s), [0, .3, s], [1500, 900, 380]), slope=16, res=7) * env(s, (0, 0), (.08, 1), (.9, .55), (s, 0)) * wobble(s, 9, .45, 3211) * 1.3
    rub = grains(s, np.interp(T(s), [0, .05, .5, s], [60, 260, 60, 0]), 3212, 220, 2600, (.002, .02)) * .5
    return drive(sink + pour + rub + mix(s, (squelch(.9, 3213, 200, 1500), .1, 1.0), (glops(2.0, 11, 3214), .15, .9), (mouth(.9, 3216), .75, .45), (slap(1.6, 3217), 0, 1.6), (slap(1.0, 3219), .5, 1.0)), 1.2)


def slap(s, seed, amp=1.0):
    """濡れた泥の表面が鳴る「ぴちゃ・ねちゃ」。泥の音に輪郭を付ける高い層"""
    return (bp(noise(s, seed, .1), 1500, 4200) * hit(s, .001, .035) + grains(s, np.interp(T(s), [0, .06, s], [90, 200, 10]), seed + 1, 1100, 4000, (.004, .018)) * .7) * amp


def mouth(s, seed):
    """大鯰が喉を鳴らす「ぐぼぉ」"""
    t = T(s)
    f = np.interp(t, [0, s * .3, s], [62, 88, 54])
    v = saw(f, seed=seed) * swell(s, .35, 1.2, 1.6)
    v = v * (1 + .5 * np.sin(2 * np.pi * 27 * t))
    a = np.interp(t, [0, s * .4, s], [280, 620, 300])
    return tvf(v, 90, a, slope=18, res=14) * 1.1 + bp(v, 700, 1500) * .3


@sound('doton.doronuma.loop', ja='泥の渦がうごめく', en='Mud whirl churns', loop=True, dist=30)
def _(k):
    s = 5.2
    run = tvf(noise(s, 3220, .9), 160, 480 + 130 * np.sin(2 * np.pi * T(s) / 1.3), slope=20, res=8) * wobble(s, 4, .4, 3221) * 1.1
    wet = bp(noise(s, 3222, .3), 1200, 3400) * wobble(s, 15, .7, 3223) * .75
    return loop(drive(run + wet + glops(s, 7, 3224) * .9, 1.35), .6)


@sound('doton.doronuma.gulp', ja='大鯰が泥を呑む', en='Giant catfish gulps', var=3, dist=34)
def _(k):
    s = .95
    return drive(mix(s, (mouth(.5, 3240 + k), 0, .45), (slap(.6, 3270 + 2 * k), .27, 1.7), (thump(.4, 190, 58, .06, .11), .27, 1.4), (smack(.2, 3245 + k, 260, 1900, .03), .27, 1.0), (glop(.22, 120 + 18 * k, 300, 3250 + k), .36, 1.0), (squelch(.45, 3255 + k), .28, .8), (glops(.5, 12, 3260 + 20 * k, 180, 420), .42, .5)), 1.6)


@sound('doton.doronuma.spit', ja='大鯰が泥ごと吐き出す', en='Catfish spews the mire', dist=48)
def _(k):
    s = 1.9
    blow = mix(s, (mouth(.45, 3300), 0, .9), (thump(.8, 170, 40, .06, .22), .10, 1.6), (tvf(noise(1.0, 3301, .5), 260, np.interp(T(1.0), [0, .1, 1], [900, 2700, 500]), slope=14) * env(1.0, (0, 0), (.02, 1), (1.0, 0), curve=1.8), .10, 1.7))
    rain = mix(s, *[(smack(.12, 3310 + i, 260, 1700, .018), .55 + rng(3310 + i).uniform(0, .95), rng(3340 + i).uniform(.15, .5)) for i in range(22)])
    return reverb(drive(blow + rain + mix(s, (glops(1.4, 14, 3305), .3, .6), (slap(1.6, 3306), .10, 1.8), (slap(1.2, 3308), .6, 1.2)), 1.6), .7, .08, hi=3000)


@sound('doton.doronuma.bake', ja='泥が素焼きに焼き固まる', en='Mire bakes to clay', dist=44)
def _(k):
    s = 1.7
    rush = tvf(noise(s, 3400, .4), 260, np.interp(T(s), [0, .35, .8, s], [900, 4200, 2200, 700]), slope=16) * env(s, (0, 0), (.30, 1), (.55, .7), (s, 0)) * 1.1
    low = sine(glide(s, 70, 130, .3)) * env(s, (0, 0), (.3, 1), (.6, 0), (s, 0)) * .7
    tick = mix(s, *[(pebble(.16, 3410 + i, 900 + 160 * (i * 5 % 7), .03), .30 + 1.1 * (i / 26) ** 1.5, .65 - .018 * i) for i in range(26)])
    return reverb(drive(rush + low + tick + mix(s, (crack(.8, 3450, .8), .36, .6)), 1.5), .6, .08)


@sound('doton.doronuma.shatter', ja='素焼きの沼が砕け散る', en='Clay mire shatters', dist=48)
def _(k):
    s = 1.8
    shard = mix(s, *[(modes(.4, np.array([1, 1.51, 2.7, 4.1]) * rng(3500 + i).uniform(420, 1500), [.05, .04, .025, .015], [1, .7, .5, .3], 3530 + i), 0 if i < 5 else rng(3560 + i).uniform(.04, 1.1), .7 if i < 5 else rng(3600 + i).uniform(.12, .45)) for i in range(36)])
    return reverb(drive(shard + mix(s, (thump(.8, 180, 42, .05, .2), 0, 1.4), (bp(noise(.5, 3650, .4), 400, 4200) * hit(.5, .0006, .08), 0, 1.2)) + grains(s, np.interp(T(s), [0, .1, .6, s], [200, 300, 90, 0]), 3651, 500, 4400, (.002, .014)) * .5, 1.6), .8, .1)


# ---------------------------------------------------------------- 岩鎧
def clack(s, seed, base=300, amp=1.0):
    """厚い石板が噛み合う「ガッ」。重い鳴りは短く、石粉がこぼれる"""
    return (modes(s, np.array([1, 1.47, 2.12, 3.3, 4.7, 6.9]) * base * rng(seed).uniform(.94, 1.06), [.075, .055, .035, .02, .012, .008], [1, .85, .7, .5, .35, .25], seed, bend=.05)
            + bp(noise(s, seed + 1), 700, 4800) * hit(s, .0004, .012) * 1.5 + grains(s, np.interp(T(s), [0, .03, s], [100, 200, 0]), seed + 2, 700, 3800, (.002, .010)) * .4) * amp


@sound('doton.iwayoroi.don', ja='岩の板が地から剥がれる', en='Stone plates tear free', dist=32)
def _(k):
    s = 1.3
    return reverb(drive(mix(s, (crack(1.0, 3700, 1.2), 0, 1.0), (thump(.6, 140, 46, .05, .15), 0, 1.2), (tvf(noise(.9, 3750, .7), 200, np.interp(T(.9), [0, .4, .9], [500, 2000, 700]), slope=18) * swell(.9, .45), .1, .8), *[(pebble(.2, 3760 + i, 380 + 60 * i, .04), .12 + .05 * i, .4) for i in range(6)]), 1.6), .5, .08)


@sound('doton.iwayoroi.lock', ja='岩の鎧が噛み合う', en='Stone armor locks in place', var=4, dist=26)
def _(k):
    s = .55
    return drive(mix(s, (clack(.45, 3800 + 10 * k, 300 + 34 * k), .012, 1.2), (clack(.3, 3805 + 10 * k, 470 + 40 * k), 0, .5), (thump(.3, 160, 78, .03, .055), .01, 1.1)), 1.7)


@sound('doton.iwayoroi.tie', ja='注連縄が締まり岩が鳴る', en='Sacred rope pulls tight', dist=32)
def _(k):
    s = 1.6
    r = rng(3850)
    creak = mix(s, *[(bp(noise(.05, 3851 + i, .3), 420 + 26 * i, 1700 + 60 * i) * hit(.05, .001, .012), .012 * i + r.uniform(0, .004), .3 + .05 * i) for i in range(16)])  # 縄が軋んで締まる
    don = sine(glide(s, 230, 118, .05)) * hit(s, .002, .20) * .8 + modes(s, np.array([1, 1.6, 2.3, 3.2]) * 215, [.20, .15, .10, .06], [1, .8, .6, .4], 3869, bend=.3) * .8 + bp(noise(s, 3870, .3), 320, 2400) * hit(s, .0008, .06) * 1.6  # 太鼓の胴
    ring = modes(1.2, np.array([1, 1.51, 2.23, 3.1]) * 340, [.22, .15, .09, .05], [1, .6, .4, .25], 3871)
    return reverb(drive(mix(s, (creak, 0, 1.0), (don[:n(1.38)], .2, 1.3), (clack(.45, 3872, 250), .2, 1.0), (ring, .2, .5)), 1.5), .7, .12)


@sound('doton.iwayoroi.chip', ja='岩の鎧が割れ落ちる', en='Armor plate breaks off', var=3, dist=28)
def _(k):
    s = 1.0
    return drive(mix(s, (crack(.7, 3900 + 40 * k, .8), 0, 1.0), (clack(.4, 3910 + 40 * k, 250), 0, .8), *[(pebble(.2, 3920 + 40 * k + i, 420 + 90 * (i * 3 % 5), .04), .16 + .10 * i * (1 - .05 * i), .5 - .07 * i) for i in range(6)]), 1.6)


@sound('doton.iwayoroi.clink', ja='岩の鎧が弾く', en='Stone armor turns the blow', var=3, dist=24)
def _(k):
    s = .5
    return drive(mix(s, (clack(.45, 4000 + 10 * k, 540 + 60 * k), 0, 1.1), (thump(.25, 190, 95, .02, .04), 0, .9), (pebble(.2, 4005 + k, 900, .03), .09, .35)), 1.6)


@sound('doton.iwayoroi.quake', ja='岩の巨体が着地する', en='Stone bulk lands', var=2, dist=36)
def _(k):
    s = 1.2
    return reverb(drive(mix(s, (thump(.8, 150, 38, .06, .2), 0, 1.6), (crack(.9, 4100 + 40 * k, 1.5), .01, .7), (bp(noise(.4, 4110 + k, .7), 240, 1800) * hit(.4, .001, .07), 0, 1.2), (clack(.3, 4120 + k, 260), .02, .5)) + grains(s, np.interp(T(s), [0, .08, .4, s], [80, 260, 70, 0]), 4130 + k, 260, 3000, (.002, .016)) * .5, 1.6), .6, .08, hi=2800)


@sound('doton.iwayoroi.off', ja='岩の鎧が弾け飛ぶ', en='Stone armor bursts apart', dist=40)
def _(k):
    s = 1.6
    return reverb(drive(mix(s, (thump(.7, 175, 44, .05, .18), .01, 1.4), (crack(1.0, 4201, 1.0), .01, .9), (whoosh(.5, 4202, 400, 2600, .2, .6, .4), .01, .7), *[(clack(.35, 4210 + 5 * i, 260 + 45 * (i * 3 % 7)), (.02 * i if i < 5 else .25 + .09 * i), .6 if i < 5 else .34) for i in range(12)]), 1.6), .6, .09)


# ---------------------------------------------------------------- 地割れ
def rip(s, t0, t1, seed, amp=1.0):
    """乾いた地面が裂けて走る: 細かな割れ音が近くから遠くへ連なる"""
    r = rng(seed)
    y = np.zeros(n(s))
    m = 26
    for i in range(m):
        u = i / (m - 1)
        f = np.array([1, 1.58, 2.44, 3.9]) * r.uniform(230, 520) * (1 - .25 * u)
        y += mix(s, (modes(.22, f, [.034, .024, .014, .008], [1, .8, .6, .4], seed + i, bend=.1) + bp(noise(.22, seed + 50 + i), 700, 5200) * hit(.22, .0004, .010) * 1.5, t0 + (t1 - t0) * u ** .85 + r.uniform(0, .008), amp * (1 - .45 * u) * r.uniform(.5, 1)))
    return y


@sound('doton.jiware.sakeru', ja='大地が裂けて走る', en='The earth tears open', dist=56)
def _(k):
    s = 2.3
    t = T(s)
    tear = tvf(noise(s, 5001, .5), 220, np.interp(t, [0, .05, .5, 1.1, s], [700, 3200, 2000, 700, 300]), slope=16) * env(s, (0, 0), (.02, 1), (.45, .8), (.9, .18), (s, 0)) * wobble(s, 42, .6, 5002) * 1.5
    y = mix(s, (thump(.8, 165, 44, .06, .17), 0, 1.4), (rip(1.4, .02, .5, 5010), 0, 1.1), (crack(1.0, 5040, 1.4), .06, .8), (crack(1.0, 5060, 1.1), .24, .6), (thump(.7, 120, 40, .08, .2), .30, .8))
    fall = grains(s, np.interp(t, [0, .3, .8, 1.6, s], [60, 260, 190, 60, 0]), 5070, 260, 2600, (.003, .018)) * .6
    return reverb(drive(y + tear + fall, 1.6), .9, .12, hi=3200)


@sound('doton.jiware.unaru', ja='裂け目の底が唸る', en='The rift growls', dist=36)
def _(k):
    s = 2.2
    t = T(s)
    growl = (saw(74 + 5 * np.sin(2 * np.pi * 1.7 * t), seed=5) * .5 + saw(111.5 + 6 * np.sin(2 * np.pi * 1.3 * t + 1), seed=6) * .4) * wobble(s, 22, .5, 5101)
    growl = tvf(growl, 90, 520 + 220 * np.sin(2 * np.pi * .8 * t), slope=18, res=8)
    pebbles = mix(s, *[(pebble(.2, 5110 + i, 520 + 80 * (i * 5 % 7), .03), .12 + .17 * i + rng(5130 + i).uniform(0, .08), .34) for i in range(11)])
    air = bp(noise(s, 5140, .6), 260, 1300) * wobble(s, 9, .6, 5141) * .6
    return drive((growl * 1.3 + air) * env(s, (0, 0), (.35, .8), (1.5, 1), (1.85, .7), (s, 0)) + pebbles, 1.4)


@sound('doton.jiware.nomu', ja='裂け目に呑まれる', en='Swallowed by the rift', var=3, dist=24)
def _(k):
    s = .8
    slip = tvf(noise(s, 5200 + k, .5), 260, np.interp(T(s), [0, .12, .5, s], [900, 2600, 900, 400])) * swell(s, .25, 1.2, 1.8) * 1.1
    return drive(mix(s, (slip, 0, 1), (thump(.3, 170, 74, .03, .07), .22, 1.0), *[(pebble(.2, 5210 + 7 * k + i, 430 + 90 * i, .035), .05 + .07 * i, .45) for i in range(5)]), 1.5)


@sound('doton.jiware.tojiru', ja='大地が轟音とともに閉じる', en='The earth slams shut', dist=72)
def _(k):
    s = 2.8
    t = T(s)
    drag = tvf(noise(.16, 5300, .7), 200, 2200) * swell(.16, .9, 1.6, .6)
    slam = thump(1.6, 190, 38, .05, .34) * 1.7 + bp(noise(1.6, 5301, .4), 240, 3000) * hit(1.6, .0008, .075) * 1.8 + modes(1.6, np.array([172, 268, 391, 604, 910, 1480]), [.20, .15, .11, .07, .045, .03], [1, .9, .8, .6, .5, .4], 5302, bend=.12) * .8
    y = mix(s, (drag, 0, .8), (slam, .10, 1.0), (crack(1.0, 5310, 1.6), .105, .8), (clack(.45, 5320, 235), .12, .9), (clack(.4, 5321, 300), .19, .5), (thump(.7, 120, 40, .06, .2), .24, .7))
    rain = grains(s, np.interp(t, [0, .2, .6, 1.4, s], [0, 60, 240, 90, 0]), 5330, 320, 3000, (.003, .016)) * .65
    return reverb(drive(y + rain, 1.7), 1.1, .13, hi=2800)


# ---------------------------------------------------------------- 浮岩群
@sound('doton.fugangun.nuku', ja='大岩が地から引き抜かれる', en='Boulders wrench free', dist=48)
def _(k):
    s = 2.0
    t = T(s)
    y = mix(s, (thump(.7, 170, 46, .05, .16), 0, 1.2), *[(crack(.8, 5400 + 17 * i, 1.0 + .06 * i), .02 + .085 * i, .62 - .03 * i) for i in range(6)])
    lift = tvf(noise(s, 5450, .7), 200, np.interp(t, [0, .5, .9, s], [500, 1500, 2100, 500])) * swell(s, .45, 1.4, 2.0) * .9
    hum = modes(s, np.array([146, 219.5, 293, 440]), [.7, .6, .45, .3], [1, .7, .5, .25], 5451) * env(s, (0, 0), (.35, 1), (s, 0)) * .6
    grit = grains(s, np.interp(t, [0, .1, .7, s], [160, 260, 130, 0]), 5452, 400, 3200, (.002, .014)) * .5
    return reverb(drive(y + lift + hum + grit, 1.5), .7, .1)


@sound('doton.fugangun.loop', ja='浮いた岩が唸り巡る', en='Boulders circle, humming', loop=True, dist=22)
def _(k):
    s = 4.4
    t = T(s)
    hum = (np.sin(2 * np.pi * 146 * t + .5 * np.sin(2 * np.pi * .9 * t)) * .5 + np.sin(2 * np.pi * 220 * t) * .35 + np.sin(2 * np.pi * 293.5 * t) * .2) * (.7 + .3 * np.sin(2 * np.pi * 1.36 * t))
    pas = tvf(noise(s, 5500, .8), 220, 620 + 380 * np.sin(2 * np.pi * 1.36 * t), slope=16) * (.55 + .45 * np.sin(2 * np.pi * 1.36 * t + .7)) * 1.0
    grit = grains(s, 26, 5501, 700, 3600, (.002, .009)) * .4
    rub = mix(s, *[(pebble(.2, 5510 + i, 360 + 70 * (i * 3 % 5), .04), .3 + .52 * i, .22) for i in range(8)])
    return loop(drive(hum * .55 + pas + grit + rub, 1.2), .5)


@sound('doton.fugangun.utsu', ja='大岩を撃ち出す', en='Boulder is hurled', var=4, dist=36)
def _(k):
    s = .9
    return drive(mix(s, (clack(.4, 5600 + 9 * k, 250 + 22 * k), 0, .9), (thump(.45, 190, 62, .04, .10), 0, 1.3), (whoosh(.7, 5601 + 9 * k, 240, 1900 + 120 * k, .25, .9, .3), .01, 1.0)), 1.6)


@sound('doton.fugangun.ataru', ja='大岩が砕け散る', en='Boulder shatters', var=4, dist=48)
def _(k):
    s = 1.3
    r = rng(5700 + k)
    y = mix(s, (thump(.9, 180, 46, .05, .18), 0, 1.4), (crack(1.0, 5710 + 30 * k, 1.1), 0, .9), (clack(.45, 5720 + 30 * k, 240 + 18 * k), 0, .9), (bp(noise(.4, 5730 + k, .4), 300, 3200) * hit(.4, .0006, .05), 0, 1.3), *[(pebble(.22, 5740 + 11 * k + i, r.uniform(330, 760), .04), .14 + .09 * i + r.uniform(0, .04), .5 - .06 * i) for i in range(6)])
    return reverb(drive(y, 1.6), .6, .08, hi=3400)


@sound('doton.fugangun.ishigaki', ja='岩が噛み合い石垣になる', en='Boulders lock into a wall', dist=32)
def _(k):
    s = .9
    return drive(mix(s, *[(clack(.4, 5800 + 13 * i, 230 + 40 * (i * 2 % 5)), .028 * i, 1.0 - .06 * i) for i in range(6)], (thump(.5, 150, 58, .04, .12), .14, 1.1), (whoosh(.3, 5860, 300, 1700, .6), 0, .5)), 1.6)


@sound('doton.fugangun.ukeru', ja='石垣が受け止める', en='The stone wall holds', var=3, dist=28)
def _(k):
    s = .6
    return drive(mix(s, (clack(.45, 5900 + 10 * k, 300 + 36 * k), 0, 1.2), (thump(.35, 175, 80, .03, .07), 0, 1.1), (grains(.4, 120, 5905 + k, 600, 3400, (.002, .010)) * env(.4, (0, 1), (.4, 0)), .03, .35)), 1.6)


@sound('doton.fugangun.haku', ja='岩が次々に撃ち放たれる', en='The whole ring lets fly', dist=48)
def _(k):
    s = 1.4
    return reverb(drive(mix(s, (thump(.6, 160, 44, .05, .18), 0, 1.3), (whoosh(.5, 6000, 260, 2200, .3), 0, .8), *[(clack(.3, 6010 + 7 * i, 250 + 26 * i), .10 * i, .6) for i in range(6)], (tvf(noise(1.2, 6050, .7), 200, 1500) * swell(1.2, .3), .05, .7)), 1.5), .6, .08)


# ---------------------------------------------------------------- 山崩し
def rumble(s, seed, lo=60, hi=520):
    """腹に響く地鳴り。小さなスピーカーでも聞こえるよう、200Hz台の揺れを混ぜる"""
    return tvf(noise(s, seed, 1.1), lo, hi, slope=14) * wobble(s, 9, .55, seed + 1) * 1.6 + bp(noise(s, seed + 2, .6), 190, 760) * wobble(s, 17, .6, seed + 3) * .8


@sound('doton.yamakuzushi.tame', ja='山が身じろぎする', en='A mountain stirs', loop=True, dist=40)
def _(k):
    s = 4.0
    y = rumble(s, 6100) * .8 + grains(s, 60, 6110, 300, 2400, (.003, .016)) * .45
    y += mix(s, *[(crack(.8, 6120 + 13 * i, 1.3), .4 + .85 * i, .32) for i in range(4)])
    return loop(drive(y, 1.4), .5)


@sound('doton.yamakuzushi.nuku', ja='山が根こそぎ引き抜かれる', en='A mountain is torn from its roots', dist=120)
def _(k):
    s = 4.2
    t = T(s)
    don = thump(1.4, 210, 42, .06, .32) * 1.5 + modes(1.4, np.array([104, 163, 241, 352, 530]), [.42, .32, .24, .16, .10], [1, .9, .7, .5, .35], 6200, bend=.1)
    y = mix(s, (don, 0, 1.3), *[(crack(1.0, 6210 + 23 * i, 1.7 - .06 * i), .05 + .24 * i + .05 * (i % 3), .75 - .05 * i) for i in range(9)], *[(rip(.9, 0, .5, 6400 + 60 * i, .8), .25 + .5 * i, .5) for i in range(4)])
    heave = rumble(s, 6500, 70, np.interp(t, [0, .6, 2.2, s], [400, 1300, 900, 300])) * env(s, (0, 0), (.10, .8), (.9, 1), (2.6, .7), (s, 0)) * 1.1
    return reverb(drive(y + heave + grains(s, np.interp(t, [0, .3, 2.4, s], [80, 260, 160, 0]), 6510, 260, 2800, (.003, .018)) * .55, 1.6), 1.5, .16, hi=2600)


@sound('doton.yamakuzushi.suzu', ja='頂の鈴がひとつ鳴る', en='A single bell on the summit', dist=90)
def _(k):
    s = 2.4
    y = mix(s, (bell(1318.5, 2.2, 6600, .75), 0, .7), (bell(1975.5, 1.8, 6601, .5), .004, .3), (bell(1318.5, 1.6, 6602, .5), .19, .25))
    wind = bp(noise(s, 6610, .8), 300, 1100) * swell(s, .3) * .25
    return reverb(y + wind, 2.0, .3)


@sound('doton.yamakuzushi.ochiru', ja='山が落ちてくる', en='The mountain comes down', dist=120)
def _(k):
    s = 1.0
    t = T(s)
    return drive(tvf(noise(s, 6700, .8), 160, np.interp(t, [0, .45, s], [500, 2600, 1200]), slope=16, res=6) * env(s, (0, 0), (.36, 1), (.46, .9), (.62, .1), (s, 0)) * 1.8 + sine(glide(s, 320, 120, .25)) * env(s, (0, 0), (.3, .5), (.45, .4), (.6, 0), (s, 0)) * .5, 1.5)


@sound('doton.yamakuzushi.shoutotsu', ja='山が大地を打つ', en='The mountain strikes the earth', dist=160)
def _(k):
    s = 4.0
    t = T(s)
    slam = thump(2.4, 230, 34, .06, .55) * 2.0 + bp(noise(2.4, 6800, .5), 200, 3600) * hit(2.4, .0008, .13) * 2.0 + modes(2.4, np.array([92, 141, 208, 309, 467, 702, 1050]), [.6, .5, .4, .3, .2, .12, .07], [1, 1, .9, .8, .6, .45, .3], 6801, bend=.16) * 1.1
    taiko = modes(1.6, np.array([118, 188, 252, 311]), [.42, .28, .2, .14], [1, .7, .5, .35], 6803, bend=.5, bend_tau=.03) + bp(noise(1.6, 6804), 500, 2600) * hit(1.6, .0005, .016)
    y = mix(s, (slam, 0, 1.0), (taiko, .002, 1.0), (crack(1.0, 6810, 1.9), .01, .9), (crack(1.0, 6830, 1.6), .13, .6), (thump(1.2, 150, 38, .08, .3), .20, .9), (thump(1.0, 130, 40, .08, .25), .42, .6))
    return reverb(drive(y + rumble(s, 6850, 70, 700) * env(s, (0, 0), (.15, .7), (1.2, .45), (s, 0)) + grains(s, np.interp(t, [0, .3, 1.2, s], [40, 280, 130, 0]), 6860, 280, 3000, (.003, .018)) * .6, 1.8), 1.8, .18, hi=2600)


@sound('doton.yamakuzushi.kuzureru', ja='山肌が崩れて押し寄せる', en='The mountainside gives way', dist=120)
def _(k):
    s = 4.6
    t = T(s)
    r = rng(6900)
    roar = rumble(s, 6901, 80, np.interp(t, [0, .5, 1.6, 3, s], [500, 1700, 2200, 1000, 300])) * env(s, (0, 0), (.25, .7), (1.0, 1), (2.2, .8), (s, 0)) * 1.4
    rocks = mix(s, *[((clack(.45, 6920 + 7 * i, r.uniform(170, 420)) if i % 3 else crack(.9, 6920 + 7 * i, r.uniform(1.0, 1.9)) * .9), float(np.clip(r.normal(1.3, .8), .02, 3.7)), r.uniform(.3, .85)) for i in range(34)])
    trees = mix(s, *[(wood(.4, 260 + 60 * i, 7200 + i, .06), .5 + .42 * i, .5) for i in range(5)])
    grit = grains(s, np.interp(t, [0, .4, 1.8, 3.4, s], [60, 420, 380, 110, 0]), 7250, 300, 3600, (.002, .018)) * .7
    return reverb(drive(roar + rocks + trees + grit, 1.6), 1.2, .14, hi=3000)


# ---------------------------------------------------------------- 国引き
def tsuna(s, seed, lo=70, hi=190, up=1.0):
    """太い綱が軋む: 撚りが滑って、ぎしぎしと刻む"""
    t = T(s)
    r = rng(seed)
    f = np.interp(t, [0, s * .6, s], [lo, hi, hi * .8]) * up
    tick = (np.sin(2 * np.pi * np.cumsum(f * (1 + .25 * lp(noise(s, seed), 9))) / SR) > .93).astype(float)
    tick = np.diff(tick, prepend=0).clip(0) * r.uniform(.5, 1, len(t))
    body = np.zeros(len(t))
    for q, g in ((420, 1.0), (760, .8), (1330, .5), (2400, .3)):
        body += bp(tick, q * .86, q * 1.16) * g * 9
    return body + bp(noise(s, seed + 1, .4), 900, 4200) * np.convolve(tick, np.ones(180) / 60, 'same') * .5


def ooh(s, f0, seed, a=(430, 820, 2350), b=(720, 1150, 2500), at=.3, brk=1.0):
    """腹から出す大勢の掛け声。母音は a から b へ開く"""
    t = T(s)
    r = rng(seed)
    y = np.zeros(len(t))
    for i in range(7):
        det = r.uniform(.965, 1.035) * (1 if i % 3 else .5 if i else 1)
        f = f0 * det * (1 + .05 * np.exp(-t / .05) + .012 * np.sin(2 * np.pi * (5 + r.random()) * t + i * 2) - .12 * np.clip((t - s * .55) / (s * .45), 0, 1))
        y += np.roll(saw(f, seed=seed + i), n(r.uniform(0, .022)))
    y = y / 7 + noise(s, seed + 40, .5) * .10
    mv = np.clip((t - at * .5) / at, 0, 1)
    out = np.zeros(len(t))
    for k, (p, q, g, w) in enumerate(zip(a, b, (1, .8, .28), (.16, .13, .10))):
        out += (bp(y, p * (1 - w), p * (1 + w)) * (1 - mv) + bp(y, q * (1 - w), q * (1 + w)) * mv) * g * 3
    return out * brk


def wadaiko(s, seed, f=74, g=1.0):
    """胴の深い大太鼓"""
    return (modes(s, np.array([1, 1.59, 2.14, 2.65, 3.3]) * f * 1.6, [.50, .30, .2, .13, .08], [1, .75, .5, .35, .2], seed, bend=.4, bend_tau=.03) + sine(glide(s, f * 1.9, f, .04)) * hit(s, .001, .34) * 1.0 + bp(noise(s, seed + 1), 500, 2800) * hit(s, .0004, .014)) * g


def nami(s, seed, lo=240, hi=1500):
    """寄せる波"""
    t = T(s)
    return tvf(noise(s, seed, .7), 130, np.interp(t, [0, s * .35, s], [lo, hi, lo * 1.4]), slope=12) * env(s, (0, 0), (s * .35, 1), (s, 0), curve=1.6)


def kamome(seed, up=1.0):
    """鴎の一声"""
    s = .34
    t = T(s)
    f = np.interp(t, [0, .05, .14, s], [980, 1480, 1310, 860]) * up
    y = saw(f, seed=seed) * .5 + sine(f * 2.01) * .3
    return bp(y, 900, 5200) * env(s, (0, 0), (.03, 1), (.18, .7), (s, 0)) * (1 + .4 * np.sin(2 * np.pi * 46 * t))


@sound('doton.kunibiki.nageru', ja='太い綱が唸って飛ぶ', en='A great rope whirls and flies', dist=56)
def _(k):
    s = 1.7
    w = mix(s, *[(whoosh(.30, 8000 + i, 180 + 30 * i, 1100 + 240 * i, .5, .7, .5), .02 + .125 * i, .45 + .10 * i) for i in range(4)])
    thr = whoosh(1.0, 8010, 260, 3600, .16, .5, .5)
    run = tsuna(1.1, 8011, 240, 90) * env(1.1, (0, 0), (.06, 1), (.6, .6), (1.1, 0)) * .5 + bp(noise(1.1, 8012, .3), 1200, 5200) * env(1.1, (0, 0), (.05, .5), (1.1, 0)) * .30
    return reverb(drive(mix(s, (w, 0, 1), (thr, .47, 1.3), (run, .54, .8), (thump(.5, 150, 60, .05, .12), .48, .9)), 1.4), .8, .12)


@sound('doton.kunibiki.kakaru', ja='沖の陸に綱が掛かる', en='The rope catches distant land', dist=130)
def _(k):
    s = 2.8
    far = lp(thump(2.0, 120, 33, .08, .55) * 1.8 + rumble(2.0, 8051, 50, 420) * env(2.0, (0, 0), (.04, 1), (2.0, 0), curve=2) * 1.1, 1500)
    pin = modes(1.4, np.array([96, 191, 288, 402, 517]), [.5, .36, .24, .16, .10], [1, .8, .55, .35, .2], 8052, bend=.22, bend_tau=.08) * .9 + bp(noise(1.4, 8053), 700, 3600) * hit(1.4, .0006, .02)
    return reverb(drive(mix(s, (far, 0, 1.2), (crack(1.0, 8054, 1.9), .0, .55), (pin, .10, .8), (tsuna(.8, 8055, 160, 60) * env(.8, (0, 0), (.03, 1), (.8, 0)), .10, .7)), 1.5), 2.2, .30, hi=2400)


@sound('doton.kunibiki.hiku', ja='「国来」と綱を引く', en='Heave! The rope strains', var=3, dist=56)
def _(k):
    s = 1.25
    v = ooh(.62, 118 * (1 + .03 * k), 8100 + 30 * k, at=.16) * env(.62, (0, 0), (.05, 1), (.34, .85), (.62, 0))
    cr = tsuna(.7, 8110 + 30 * k, 60, 210, 1 + .08 * k) * env(.7, (0, .2), (.18, 1), (.45, .7), (.7, 0))
    feet = grains(s, np.interp(T(s), [0, .14, .22, .6, s], [0, 40, 260, 60, 0]), 8120 + 30 * k, 260, 2400, (.003, .014)) * .5
    return reverb(drive(mix(s, (v, .10, 1.15), (cr, .06, .75), (wadaiko(1.0, 8130 + k, 72), .24, 1.0), (thump(.5, 140, 48, .05, .14), .24, .7)) + feet, 1.5), .9, .13)


@sound('doton.kunibiki.hyoushi', ja='拍が合う', en='In time with the heave', dist=24)
def _(k):
    s = .5
    return reverb(wood(.30, 880, 8160, .05) * .9 + mix(s, (wood(.25, 1320, 8161, .035), .012, .5))[:n(.30)], .5, .2)


@sound('doton.kunibiki.ugoku', ja='国が海を滑る', en='The land slides across the sea', var=3, dist=130)
def _(k):
    s = 2.0
    t = T(s)
    r = rng(8200 + k)
    low = rumble(s, 8201 + 10 * k, 50, np.interp(t, [0, .3, s], [300, 760, 220])) * env(s, (0, 0), (.16, 1), (.7, .6), (s, 0)) * 1.3
    groan = lp(saw(np.interp(t, [0, .3, 1.1, s], [44, 63, 52, 40]) * (1 + .03 * k), seed=8203 + k), 420) * env(s, (0, 0), (.2, .7), (1.2, .4), (s, 0)) * .9
    birds = mix(s, *[(kamome(8210 + 7 * k + i, r.uniform(.9, 1.2)), r.uniform(.15, 1.4), r.uniform(.06, .15)) for i in range(5)])
    return reverb(drive(low + groan + nami(s, 8204 + k, 300, 2100) * .9, 1.4) + birds, 1.6, .22, hi=3800)


@sound('doton.kunibiki.nami', ja='霧の海が鳴る', en='A sea of fog, breaking softly', loop=True, dist=60)
def _(k):
    s = 8.0
    r = rng(8300)
    y = mix(s, *[(nami(3.0, 8301 + i, 220, 1300 + 200 * (i % 3)), 1.02 * i, .55 + .2 * (i % 2)) for i in range(6)])
    y += tvf(noise(s, 8310, 1.1), 70, 420) * .45
    y += mix(s, *[(kamome(8320 + i, r.uniform(.88, 1.18)), t0, g) for i, (t0, g) in enumerate(((1.0, .06), (1.36, .05), (3.7, .035), (5.5, .06), (5.8, .045), (6.2, .03)))])
    return loop(y, 1.0)


@sound('doton.kunibiki.semaru', ja='岬が霧を割って迫る', en='The headland bears down through the fog', dist=130)
def _(k):
    s = 1.1
    t = T(s)
    up = np.clip(t / .72, 0, 1) ** 1.6
    rise = rumble(s, 8400, 60, 300 + 2400 * up) * (.25 + 1.3 * up) + tvf(noise(s, 8401, .6), 200, 500 + 3200 * up, slope=16, res=4) * up * 1.1
    v = ooh(s, 128, 8402, at=.5) * (.35 + .8 * up)
    drums = mix(s, *[(wadaiko(.5, 8410 + i, 80 + 3 * i), x, .40 + .09 * i) for i, x in enumerate((0, .20, .36, .48, .57, .65, .71))])
    return drive((rise + v * .9) * env(s, (0, .2), (.72, 1), (.80, .06), (s, 0)) + drums * env(s, (0, 1), (.8, 1), (.98, 0), (s, 0)), 1.5)


@sound('doton.kunibiki.shoutotsu', ja='国が乗り上げる', en='Land runs aground upon land', dist=160)
def _(k):
    s = 4.2
    t = T(s)
    slam = thump(2.6, 210, 32, .07, .6) * 2.0 + bp(noise(2.6, 8500, .5), 180, 3200) * hit(2.6, .0008, .15) * 1.9 + modes(2.6, np.array([88, 133, 197, 296, 441, 670]), [.65, .5, .4, .3, .2, .1], [1, 1, .9, .7, .5, .3], 8501, bend=.18)
    grind = tvf(noise(s, 8502, .8), 90, np.interp(t, [0, .2, 1.0, s], [900, 2600, 1100, 200]), slope=14) * wobble(s, 26, .8, 8503) * env(s, (0, 0), (.08, 1), (.9, .7), (1.7, .1), (s, 0)) * 1.2
    sea = nami(2.8, 8504, 500, 4200) * 1.2
    y = mix(s, (slam, 0, 1), (wadaiko(1.8, 8505, 62, 1.2), .002, 1), (crack(1.0, 8510, 1.9), .01, .9), (crack(1.0, 8520, 1.7), .16, .7), (crack(1.0, 8530, 1.5), .37, .6), (crack(1.0, 8540, 1.8), .62, .5), (sea, .12, .8), (wood(.5, 210, 8550, .08), .24, .6), (wood(.5, 160, 8551, .09), .52, .5))
    return reverb(drive(y + grind + rumble(s, 8560, 60, 600) * env(s, (0, 0), (.1, .8), (1.4, .5), (s, 0)) + grains(s, np.interp(t, [0, .2, 1.4, s], [60, 340, 150, 0]), 8561, 280, 3000, (.003, .018)) * .6, 1.8), 1.9, .18, hi=2700)


@sound('doton.kunibiki.kuzure', ja='崖が崩れ落ちる', en='The cliffs give way', dist=100)
def _(k):
    s = 3.2
    t = T(s)
    r = rng(8600)
    roar = rumble(s, 8601, 80, np.interp(t, [0, .5, 1.4, s], [500, 1900, 1100, 240])) * env(s, (0, 0), (.3, .9), (1.5, .6), (s, 0)) * 1.1
    rocks = mix(s, *[((clack(.45, 8610 + 7 * i, r.uniform(170, 420)) if i % 3 else crack(.9, 8610 + 7 * i, r.uniform(1.0, 1.8)) * .9), float(np.clip(r.normal(.9, .6), .02, 2.3)), r.uniform(.3, .8)) for i in range(20)])
    return reverb(drive(roar + rocks + grains(s, np.interp(t, [0, .4, 1.4, s], [40, 340, 160, 0]), 8650, 300, 3400, (.002, .018)) * .6, 1.6), 1.2, .14, hi=3000)


@sound('doton.kunibiki.iwa', ja='岩が落ちて弾む', en='A fallen rock bounces', var=3, dist=32)
def _(k):
    s = .9
    return drive(mix(s, (thump(.5, 170, 52, .04, .13), 0, 1.2), (crack(.8, 8700 + 11 * k, 1.2), 0, .8), (clack(.35, 8701 + 11 * k, 250 + 30 * k), .20 + .03 * k, .5), (clack(.3, 8702 + 11 * k, 330), .38, .3)), 1.5)


@sound('doton.kunibiki.kui', ja='大杭が地から突き立つ', en='A great stake drives up from the earth', dist=48)
def _(k):
    s = 1.2
    return reverb(drive(mix(s, (crack(1.0, 8750, 1.1), 0, .8), (wood(.6, 150, 8751, .10), .02, 1.2), (wood(.5, 235, 8752, .07), .02, .7), (thump(.7, 150, 46, .05, .20), .01, 1.1)), 1.5), .7, .12)


@sound('doton.kunibiki.shimeru', ja='綱が杭を締め上げる', en='Rope tightens round the stake', dist=32)
def _(k):
    s = .8
    return drive(tsuna(s, 8780, 60, 260) * env(s, (0, .1), (.16, 1), (.34, .6), (s, 0)) * 1.1 + mix(s, (wood(.4, 190, 8781, .07), .17, .8), (thump(.3, 170, 70, .03, .08), .17, .6)), 1.4)


@sound('doton.kunibiki.shizumaru', ja='海が静まり、岬が霧に還る', en='The sea falls quiet', dist=60)
def _(k):
    s = 4.0
    b = bell(392, 3.2, 8800)
    return reverb(nami(s, 8801, 200, 1100) * .8 + mix(s, (b, .10, .28), (kamome(8802, .9), 1.5, .05), (kamome(8803, 1.0), 1.85, .035)) + rumble(s, 8804, 50, 260) * env(s, (0, .5), (s, 0)) * .3, 1.8, .25)


# ---------------------------------------------------------------- 将棋倒し
def koma(s, base, seed, size=1.0):
    """石の駒が石を打つ「パチリ」: 乾いた高い当たりのすぐ下に、重い石の鳴り"""
    y = modes(s, np.array([1, 1.62, 2.41, 3.77, 5.6]) * base, np.array([.085, .06, .036, .018, .010]) * size, [1, .8, .7, .5, .35], seed, bend=.04)
    return drive(y + bp(noise(s, seed + 1), 1100, 6500) * hit(s, .0003, .006) * 1.5 + sine(glide(s, 190 / size, 74 / size, .03)) * hit(s, .001, .075 * size) * .8, 1.6)


@sound('doton.shougidaoshi.pachi', ja='石の駒が打たれる「パチリ」', en='A stone piece is played', var=4, dist=48)
def _(k):
    return reverb(koma(.6, 520 + 34 * k, 9000 + 9 * k), .5, .14)


@sound('doton.shougidaoshi.ou', ja='王の駒が据わる', en='The king is set down', dist=72)
def _(k):
    s = 1.6
    return reverb(mix(s, (koma(1.0, 230, 9050, 2.2), 0, 1.0), (thump(1.0, 160, 42, .06, .26), 0, 1.1), (crack(.9, 9051, 1.3), .01, .35)), 1.1, .18)


@sound('doton.shougidaoshi.osu', ja='最初の一枚を押す', en='The first piece is pushed', dist=24)
def _(k):
    s = .7
    rub = bp(noise(.35, 9060, .4), 300, 2200) * env(.35, (0, 0), (.08, .6), (.35, 0)) * .5
    return mix(s, (rub, 0, 1), (koma(.4, 430, 9061, .7), .12, .5))


@sound('doton.shougidaoshi.kata', ja='駒が駒を倒す「カタ」', en='Piece topples piece', var=4, dist=56)
def _(k):
    s = .8
    return reverb(mix(s, (koma(.6, 390 + 26 * k, 9100 + 11 * k, 1.3), 0, 1.0), (clack(.4, 9101 + 11 * k, 250 + 18 * k), .012, .6), (thump(.5, 165, 58, .035, .12), .10, .75), (grains(.6, np.interp(T(.6), [0, .1, .6], [60, 200, 0]), 9102 + 11 * k, 400, 3200, (.002, .012)), .08, .35)), .5, .10)


@sound('doton.shougidaoshi.gura', ja='王がぐらつき、止まる', en='The king rocks... and stands', dist=72)
def _(k):
    s = 1.0
    t = T(s)
    rock = mix(s, *[(clack(.4, 9150 + 5 * i, 165 + 14 * i, 1), x, g) for i, (x, g) in enumerate(((0, 1.0), (.18, .85), (.34, .6), (.45, .4), (.52, .22)))])
    groan = lp(saw(np.interp(t, [0, .5, s], [58, 46, 44]), seed=9160), 500) * env(s, (0, .4), (.2, .6), (.52, 0), (s, 0)) * .7
    return drive(rock + groan, 1.4)


@sound('doton.shougidaoshi.taoreru', ja='王が倒れる', en='The king falls', dist=120)
def _(k):
    s = 3.0
    t = T(s)
    slam = thump(2.0, 190, 34, .06, .48) * 1.9 + bp(noise(2.0, 9200, .5), 220, 3800) * hit(2.0, .0006, .10) * 1.8 + modes(2.0, np.array([104, 168, 247, 372, 561, 840]), [.5, .42, .3, .2, .12, .07], [1, .9, .8, .6, .4, .3], 9201, bend=.12)
    y = mix(s, (slam, 0, 1), (crack(1.0, 9210, 1.7), .004, .9), (crack(1.0, 9220, 1.4), .11, .5), (koma(.8, 260, 9230, 1.8), .24, .5), (koma(.6, 330, 9231, 1.4), .40, .32), (koma(.5, 420, 9232, 1.0), .52, .2))
    return reverb(drive(y + rumble(s, 9240, 70, 600) * env(s, (0, 0), (.08, .7), (.9, .3), (s, 0)) + grains(s, np.interp(t, [0, .15, .9, s], [60, 300, 90, 0]), 9241, 300, 3200, (.003, .016)) * .5, 1.7), 1.5, .16, hi=3000)


# ---------------------------------------------------------------- 土俵
@sound('doton.dohyou.agaru', ja='土俵が盛り上がる', en='A sumo ring heaves up', dist=56)
def _(k):
    s = 1.5
    t = T(s)
    lift = rumble(s, 9400, 60, 480) * env(s, (0, 0), (.28, 1), (.62, .5), (s, 0)) * 1.2
    grit = grains(s, np.interp(t, [0, .1, .6, s], [60, 260, 90, 0]), 9401, 300, 2600, (.003, .016)) * .6
    # 俵が順に収まる、藁の詰まった鈍い音
    y = [(thump(.3, 210 - 5 * i, 92, .02, .05) + bp(noise(.3, 9410 + i, .3), 500, 2600) * hit(.3, .002, .03) * .8, .42 + .042 * i, .34 + .012 * i) for i in range(14)]
    return reverb(drive(mix(s, (lift + grit, 0, 1), (wadaiko(1.1, 9402, 70), .40, .55), *y), 1.5), .8, .10)


@sound('doton.dohyou.shio', ja='塩がまかれる', en='A fistful of salt is thrown', dist=24)
def _(k):
    s = .8
    t = T(s)
    fling = bp(noise(s, 9420, .1), 1600, 7500) * env(s, (0, 0), (.05, 1), (.22, .12), (s, 0)) * .7
    return fling + grains(s, np.interp(t, [0, .16, .3, .6, s], [0, 60, 520, 160, 0]), 9421, 3000, 9500, (.001, .004)) * .55


@sound('doton.dohyou.shiko', ja='四股を踏む「どすこい」', en='A mighty sumo stomp', var=3, dist=72)
def _(k):
    s = 1.5
    foot = thump(1.2, 150 - 6 * k, 38, .05, .26) * 1.7 + bp(noise(1.2, 9440 + 7 * k, .5), 160, 2200) * hit(1.2, .0006, .05) * 1.3 + slap(1.2, 9441 + 7 * k, .35)
    voice = lp(ooh(.62, 118 - 5 * k, 9445 + 11 * k, (480, 860, 2400), (640, 1080, 2500), .12), 3400) * env(.62, (0, 0), (.03, 1), (.34, .8), (.62, 0))
    dust = grains(s, np.interp(T(s), [0, .05, .5, s], [0, 260, 60, 0]), 9447 + 7 * k, 500, 3800, (.002, .010)) * .4
    return reverb(drive(mix(s, (foot, 0, 1), (wadaiko(1.2, 9442 + 7 * k, 62 - 2 * k), .004, .8), (voice, .07, .34), (dust, .02, 1)), 1.6), .9, .12)


@sound('doton.dohyou.nokoru', ja='俵に足が掛かる', en='Heels catch on the straw', var=2, dist=20)
def _(k):
    s = .4
    return thump(s, 170, 80, .02, .06) + bp(noise(s, 9470 + k, .3), 700, 3600) * env(s, (0, 0), (.02, 1), (.20, .2), (s, 0)) * .8


@sound('doton.dohyou.nanori', ja='軍配が上がる', en='The war fan declares a winner', dist=80)
def _(k):
    s = 2.6
    t = T(s)
    swish = bp(noise(.4, 9480, .2), 500, 3800) * env(.4, (0, 0), (.16, 1), (.4, 0)) * .7
    ki = lambda sd: modes(.5, np.array([1180, 1905, 2730, 4100]), [.06, .04, .02, .012], [1, .7, .5, .3], sd, bend=.02) + bp(noise(.5, sd + 1), 1800, 7000) * hit(.5, .0003, .006)
    crowd = ooh(1.9, 150, 9490, (560, 980, 2450), (760, 1240, 2600), .5) * env(1.9, (0, 0), (.35, 1), (1.0, .8), (1.9, 0))
    hall = bp(noise(1.9, 9496, .5), 420, 2600) * env(1.9, (0, 0), (.4, 1), (1.9, 0)) * .5
    drum = [(wadaiko(.8, 9500 + i, 78, 1), x, g) for i, (x, g) in enumerate(((.42, .9), (.62, .5), (.78, .5), (.92, .55), (1.04, .6), (1.15, .65), (1.25, 1.0)))]
    return reverb(drive(mix(s, (swish, 0, 1), (ki(9481), .34, .6), (ki(9483), 1.25, .5), (crowd + hall, .45, .40), *drum), 1.4), 1.2, .16)


# ================================================================ 大鹿威し
def _take(k=0, f=196.0, s=1.6):
    """太い青竹が石を打つ「コーン」: 硬い節の当たりのあと、筒の中の息が鳴る"""
    kata = modes(.22, [f * q for q in (1.0, 2.72, 4.9, 7.6, 11.2)], [.060, .034, .020, .012, .007], [1, .9, .62, .4, .24], 9700 + k, bend=.05)
    tutu = (sine(f * .98, s) * hit(s, .004, .26) + sine(f * 2.96, s) * hit(s, .003, .11) * .42 + sine(f * 4.95, s) * hit(s, .002, .05) * .2)
    iki = bp(noise(s, 9710 + k), f * .9, f * 3.4) * hit(s, .003, .07) * .5
    return mix(s, (kata, 0, 1.2), (tutu, .002, .95), (iki, 0, .8), (smack(.1, 9720 + k, 900, 5200, .006), 0, .7))


def _choro(s, seed, dense=1.0):
    """水がちょろちょろと落ちる: 高さの揺れる小さな泡の音"""
    r = rng(seed)
    y = np.zeros(n(s))
    for _ in range(int(26 * s * dense)):
        at, d, f = r.uniform(0, s - .08), r.uniform(.018, .05), r.uniform(700, 2300)
        b = sine(glide(.08, f, f * r.uniform(1.15, 1.7), d)) * hit(.08, .002, d * .5)
        y += mix(s, (b, at, r.uniform(.12, .5)))
    return y + bp(noise(s, seed + 1), 1800, 5200) * .035


@sound('doton.shishiodoshi.deru', ja='庭石と竹が土から現れる', en='Garden stones and bamboo rise', dist=36)
def _(k):
    s = 1.1
    return reverb(drive(mix(s, (rumble(.5, 9730, 60, 420) * env(.5, (0, 0), (.08, 1), (.5, 0)), 0, .7), (grains(.5, 170, 9731, 300, 2600, (.003, .014)), 0, .45), (thump(.4, 140, 60, .02, .07), .12, .8), (whoosh(.3, 9732, 400, 1800, .6, .4, .4), .12, .4), (wood(.3, 300, 9733, .05), .42, 1.0), (wood(.2, 340, 9734, .04), .54, .4)), 1.4), .8, .16)


@sound('doton.shishiodoshi.tamaru', ja='竹に水が溜まっていく', en='Water trickles into bamboo', vol=.85, dist=28)
def _(k):
    s = 1.5
    x = _choro(s, 9740, 1.1) * env(s, (0, 0), (.1, 1), (1.3, 1), (s, 0))
    # 溜まるにつれて、筒の鳴る高さが上がる
    tutu = bp(noise(s, 9742), 200, 2600) * .22
    tutu = tvf(tutu, None, 480 + 900 * (T(s) / s) ** 1.6, res=.5) * env(s, (0, 0), (.2, 1), (1.3, 1), (s, 0))
    return reverb(x + tutu, .9, .24)


@sound('doton.shishiodoshi.katamuku', ja='竹が傾きはじめる', en='The bamboo begins to tip', vol=.9, dist=28)
def _(k):
    s = .9
    t = T(s)
    gi = bp(saw(92 + 40 * t + 7 * np.sin(t * 70), s), 380, 2100) * env(s, (0, 0), (.08, .5), (.30, 1), (.42, 0), (s, 0)) * .5
    return reverb(mix(s, (gi, 0, 1), (wood(.16, 420, 9750, .03), .02, .5), (whoosh(.4, 9751, 200, 900, .7, .5, .3), .1, .5)), .7, .16)


@sound('doton.shishiodoshi.koboreru', ja='竹から水がこぼれ落ちる', en='The bamboo spills', dist=36)
def _(k):
    s = 1.5
    mizu = tvf(noise(s, 9760, .2), 260, 900 + 3600 * np.exp(-T(s) / .22)) * env(s, (0, 0), (.03, 1), (.28, .7), (.55, .12), (s, 0))
    return reverb(drive(mix(s, (mizu, 0, .9), (_choro(1.3, 9761, 2.6), .05, .8), (thump(.3, 220, 90, .02, .05), .01, .6)), 1.3), .8, .18)


@sound('doton.shishiodoshi.kon', ja='「コーン」と石を打つ', en='Kon! Bamboo strikes stone', dist=96)
def _(k):
    s = 3.6
    x = mix(s, (_take(0), 0, 1.35), (thump(.6, 120, 46, .02, .10), 0, .9), (crack(.7, 9770, 1.2), 0, .45), (_take(1, 205, 1.0), .45, .42), (_take(2, 212, .8), .75, .18))
    # 遠くの山が返す
    far = lp(_take(3, 194, 1.6), 1500)
    x += mix(s, (far, .62, .16), (far, 1.08, .09), (far, 1.62, .05))
    return reverb(drive(x, 1.5), 2.6, .30)


# ---------------------------------------------------------------- 壺中
def yaki(s, f, seed, tau=.10, amp=1.0):
    """素焼きの器を叩いた音: 澄まない、短い鳴り"""
    r = np.random.default_rng(seed)
    t, o = T(s), 0
    for q, a, d in ((1, 1, 1), (1.62, .7, .8), (2.41, .55, .6), (3.35, .4, .42), (4.72, .25, .3), (6.1, .16, .2)):
        o = o + a * np.sin(2 * np.pi * f * q * (1 + r.uniform(-.02, .02)) * t + r.uniform(0, 6)) * np.exp(-t / (tau * d))
    return (o * .4 + hp(noise(s, seed + 1), 1800) * np.exp(-t / .006) * .8) * amp


def kame(s, seed, f=118, amp=1.0):
    """蓋をした壺の中から叩く、こもった音"""
    t = T(s)
    return amp * (np.sin(2 * np.pi * f * t) * np.exp(-t / .09) + .6 * lp(yaki(s, f * 2.7, seed, .05), 900) + .5 * lp(noise(s, seed), 420) * np.exp(-t / .03) * 3)


@sound('doton.kochuu.deru', ja='土がせり上がり壺になる', en='Clay rises into a jar', dist=40)
def _(k):
    s = 1.1
    return reverb(drive(mix(s, (rumble(.6, 9830, 60, 420) * env(.6, (0, 0), (.06, 1), (.36, .8), (.6, 0)), 0, .8), (grains(.5, 190, 9831, 260, 2200, (.003, .014)), 0, .4), (squelch(.36, 9832, 180, 900), .02, .5), (thump(.4, 130, 54, .02, .08), .28, .8), (yaki(.5, 262, 9833, .16), .33, .5)), 1.4), .8, .16)


@sound('doton.kochuu.suu', ja='壺が息を吸う', en='A jar inhales', dist=64)
def _(k):
    s = 1.3
    t = T(s)
    u = np.clip(t / .62, 0, 1)
    e = env(s, (0, 0), (.05, .55), (.40, .85), (.60, 1), (.64, 0), (s, 0))
    kaze = tvf(noise(s, 9840, .2), 220, 700 + 2600 * u ** 2) * e
    fue = np.sin(2 * np.pi * np.cumsum(170 + 330 * u ** 1.8 + 9 * np.sin(t * 60)) / SR) * e * .38 * (1 + .5 * noise(s, 9841, 1))
    # 最後の「すぽん」
    tt = T(.24)
    pon = np.sin(2 * np.pi * np.cumsum(240 + 640 * np.clip(tt / .05, 0, 1)) / SR) * np.exp(-tt / .045)
    return reverb(drive(mix(s, (kaze, 0, 1.0), (fue, 0, .8), (grains(.6, 90, 9842, 700, 4200, (.002, .008)) * np.linspace(.2, 1, int(.6 * SR)), 0, .28), (pon, .60, 1.3), (smack(.12, 9843, 900), .60, .35)), 1.4), .8, .18)


@sound('doton.kochuu.futa', ja='蓋が落ちて塞ぐ', en='The lid drops shut', dist=56)
def _(k):
    s = 1.4
    return reverb(drive(mix(s, (thump(.6, 150, 48, .02, .10), 0, 1.1), (yaki(.8, 214, 9850, .22), 0, 1.0), (yaki(.5, 330, 9851, .12), .07, .4), (yaki(.4, 316, 9852, .10), .12, .24), (crack(.3, 9853, .8), 0, .3)), 1.6), 1.0, .20)


@sound('doton.kochuu.gata', ja='壺の中で暴れる', en='Rattling in a jar', dist=36, var=3)
def _(k):
    s = .7
    r = np.random.default_rng(9860 + k)
    return reverb(drive(mix(s, *((kame(.3, 9861 + 7 * k + i, 104 + 26 * r.random()), .02 + .10 * i + .03 * r.random(), 1 - .2 * i) for i in range(3)), (yaki(.3, 250 + 20 * k, 9870 + k, .08), .11, .42), (yaki(.3, 238, 9874 + k, .06), .20, .25)), 1.4), .6, .14)


@sound('doton.kochuu.kakaeru', ja='壺を抱え上げる', en='A jar is hoisted', dist=28)
def _(k):
    s = .9
    return reverb(mix(s, (grains(.34, 120, 9880, 300, 1800, (.004, .016)), 0, .5), (whoosh(.4, 9881, 180, 700, .6, .5, .3), .04, .6), (kame(.3, 9882, 96), .24, .7), (yaki(.3, 268, 9883, .09), .27, .3)), .6, .12)


@sound('doton.kochuu.furu', ja='壺を振る', en='A jar is shaken', dist=48, var=3)
def _(k):
    s = .9
    return reverb(drive(mix(s, (whoosh(.26, 9890 + k, 260, 1500, .75, .5, .25), 0, .7), (kame(.4, 9893 + k, 92 + 6 * k), .03, 1.3), (kame(.3, 9896 + k, 128 + 8 * k), .13, .8), (yaki(.3, 226 + 14 * k, 9899 + k, .10), .04, .5), (grains(.3, 60, 9902 + k, 500, 2400, (.004, .012)), .06, .35), (kame(.3, 9905 + k, 146), .24, .4)), 1.5), .6, .14)


@sound('doton.kochuu.nageru', ja='壺を放り投げる', en='A jar is hurled', dist=48)
def _(k):
    s = 1.0
    t = T(s)
    huu = tvf(noise(s, 9910), 200, 700 + 380 * np.sin(2 * np.pi * 3.4 * t)) * (.55 + .45 * np.sin(2 * np.pi * 3.4 * t)) * env(s, (0, 0), (.06, 1), (.55, .7), (s, 0))
    return reverb(mix(s, (whoosh(.34, 9911, 240, 2000, .8, .4, .3), 0, .9), (huu, .06, .7), (kame(.3, 9912, 110), .10, .4)), .7, .14)


@sound('doton.kochuu.wareru', ja='壺が砕け散る', en='A jar shatters', dist=80)
def _(k):
    s = 2.4
    r = np.random.default_rng(9920)
    kake = [(yaki(.5, 300 + 1500 * r.random() ** 1.6, 9921 + 2 * i, .03 + .06 * r.random()), .02 + 1.1 * r.random() ** 1.9, .55 * (.35 + .65 * r.random())) for i in range(34)]
    # 最後に、蓋だけがくるくる回って止まる
    mawaru = [(yaki(.3, 236 + 5 * (i % 2), 9995 + i, .06), .70 + sum(.150 * .86 ** j for j in range(i)), .34 * .93 ** i) for i in range(11)]
    x = mix(s, (thump(.8, 190, 44, .02, .12), 0, 1.2), (crack(.9, 9922, 1.4), 0, .9), (yaki(.9, 176, 9923, .22), 0, .9), (hp(noise(.4, 9924), 1500) * np.exp(-T(.4) / .05), 0, .6), (grains(1.0, 130, 9925, 900, 5200, (.002, .010)) * np.exp(-T(1.0) / .3), .02, .5), *kake, *mawaru)
    return reverb(drive(x, 1.6), 1.2, .20)
