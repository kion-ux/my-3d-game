"""熔遁: 深く、濡れて、石を噛む音。火の轟きではなく、重い物が煮えて、伸びて、千切れて、冷えて鳴る。"""
from dsp import *
from nksound import sound
from parts import bell, koto, metal, thump, whoosh


def ishi(s, rate, seed, lo=240, hi=2600, long=.03):
    """石同士が当たって転がる"""
    return bp(grains(s, rate, seed, lo, hi, (.003, long), (.2, 1.0)), 200, 4200) + grains(s, np.asarray(rate) * .3, seed + 1, 1600, 4200, (.001, .006), (.2, .8)) * .5


def usu(s, seed, f0=70, rate=7.0, lo=180, hi=1500):
    """石臼: 重い石が擦れ合う、つかえながらの唸り"""
    t = T(s)
    r = np.random.default_rng(seed)
    f = f0 * (1 + .10 * np.sin(2 * np.pi * .9 * t + r.random() * 6) + .06 * np.sin(2 * np.pi * 2.3 * t))
    grip = np.clip(.35 + .9 * wobble(s, rate, 1, seed + 1), 0, 1.4)  # つかえ
    x = saw(f) + .7 * saw(f * 1.51) + 1.4 * noise(s, seed + 2, .7)
    return bp(x, lo, hi) * grip


def awa(s, rate, seed, lo=150, hi=520):
    """粘る泡: 膨れて、ぼこりと割れる"""
    r = np.random.default_rng(seed)
    out = np.zeros(n(s))
    t = 0.0
    while t < s - .22:
        q = np.interp(t, np.linspace(0, s, len(np.atleast_1d(rate))), np.atleast_1d(rate)) if np.ndim(rate) else rate
        t += r.exponential(1 / max(.2, q))
        if t > s - .22:
            break
        f, d = r.uniform(lo, hi), r.uniform(.07, .20)
        u = T(d) / d
        x = sine(f * (.62 + .9 * u ** 2)) * np.sin(np.pi * u ** 1.7) ** .7 + bp(noise(d, int(r.integers(1 << 30)), .4), f * 1.5, f * 6) * u ** 6 * .9
        out = mix(s, (out, 0, 1), (x, t, r.uniform(.25, 1)))
    return out


def juu(s, seed, bright=1.0):
    """水気が灼けて鳴く"""
    return bp(noise(s, seed), 1900, 7200 * bright) * wobble(s, 34, .6, seed + 1) * .5 + grains(s, 60, seed + 2, 1500, 4600, (.001, .007)) * .4


def hibiki(s, seed, f=52):
    """腹の下の鳴動。小さなスピーカーにも残るよう倍音を足す"""
    t = T(s)
    x = lp(noise(s, seed, 1.8), 170) * wobble(s, 7, .6, seed + 1) * 4 + saw(f * (1 + .02 * np.sin(2 * np.pi * .7 * t))) * .25 * wobble(s, 5, .5, seed + 2)
    return drive(x, 2.6) + bp(drive(x, 5), 200, 760) * .5


def ohdaiko(s, seed, f=66, up=1.0):
    return sine(glide(s, f * 2.4, f, .05)) * hit(s, .001, .42) * 1.3 + sine(glide(s, f * 4.1, f * 2.3, .04)) * hit(s, .001, .16) * .6 + bp(noise(s, seed, .3), 260, 2100) * hit(s, .0006, .028) * 1.1 * up


def bakuhatu(s, seed, size=1.0):
    """噴き出し: 硬い破裂 → 濡れた塊の腹鳴り → 石と火の尾"""
    t = T(s)
    snap = hp(noise(s, seed), 900) * hit(s, .0004, .018) * 1.4 + bp(noise(s, seed + 1, .4), 240, 1900) * hit(s, .0008, .09 * size) * 2.4
    body = tvf(noise(s, seed + 2, .9), 60, 300 + 3600 * np.exp(-t / .2) + 700 * np.exp(-t / .9), res=3) * hit(s, .004, .42 * size, .04) * 2.4
    sub = sine(glide(s, 150 / size ** .5, 36, .12 * size)) * hit(s, .002, .40 * size, .05) * 1.5
    gobo = awa(s, np.interp(np.linspace(0, 1, 9), [0, .1, .5, 1], [0, 16, 7, 1]), seed + 5, 110, 380) * hit(s, .02, .8 * size) * 1.2
    deb = ishi(s, np.interp(t, [0, .05, .4, 1.6, s], [0, 60, 110, 26, 0]), seed + 7) * .7
    return drive(squash(snap + body + sub + gobo, .75) * 1.25, 2.2) + deb * .5


# ---------------------------------------------------------------- 大噴火

@sound('yoton.daifunka.meidou', ja='大地が鳴動する', en='The ground rumbles', loop=True, dist=64)
def _(k):
    s = 4.0
    return loop(hibiki(s, 5000) * .9 + usu(s, 5004, 61, 5) * .55 + ishi(s, 16, 5008) * .5, .5)


@sound('yoton.daifunka.yobu', ja='地の底が応える', en='Something answers from below', dist=120)
def _(k):
    s = 3.4
    t = T(s)
    press = thump(.6, 190, 58, .05, .16) * 1.1
    moan = bp(saw(np.interp(t, [0, .5, 1.6, s], [58, 74, 66, 49])) + .8 * saw(np.interp(t, [0, .5, 1.6, s], [87, 112, 99, 73])) + noise(s, 5021, .8) * .9, 150, 1050) * swell(s, .42, 1.6, 1.6) * wobble(s, 4, .4, 5020) * 1.2
    return reverb(drive(mix(s, (press, 0, 1.2), (ohdaiko(1.6, 5022, 55), .30, .9), (moan, 0, 1), (hibiki(s, 5023) * swell(s, .4, 1.4, 1.5), 0, .7), (ishi(s, np.interp(t, [0, .3, 1.4, s], [0, 10, 46, 8]), 5025), 0, .6)), 1.5), 2.4, .22, hi=2600)


@sound('yoton.daifunka.uneri', ja='大地がうねり上がる', en='The land heaves upward', dist=140)
def _(k):
    s = 2.4
    t = T(s)
    tear = bp(noise(s, 5030, .5), 220, 2600) * hit(s, .004, .16) * 2.2 + grains(s, np.interp(t, [0, .02, .5, s], [0, 260, 60, 0]), 5031, 500, 3600, (.002, .02)) * .9
    push = usu(s, 5032, 84, 11, 170, 1900) * env(s, (0, 0), (.02, 1), (.55, .85), (1.3, .25), (s, 0)) * 1.5
    wet = awa(s, np.interp(np.linspace(0, 1, 9), [0, .3, 1], [22, 12, 2]), 5033, 100, 330) * env(s, (0, .9), (1.2, .5), (s, 0)) * 1.2
    return reverb(drive(squash(mix(s, (ohdaiko(1.8, 5036, 58), 0, 1.4), (sine(glide(s, 130, 40, .16)) * hit(s, .003, .5), 0, 1), (tear, 0, 1), (push, 0, 1), (wet, .05, 1)), .75), 2.0) + ishi(s, np.interp(t, [0, .1, .6, 1.6, s], [0, 60, 90, 30, 0]), 5038) * .6, 1.6, .16, hi=3000)


@sound('yoton.daifunka.funka', ja='山が火を噴く', en='The mountain erupts', dist=260)
def _(k):
    s = 7.0
    t = T(s)
    first = bakuhatu(s, 5050, 1.7)
    second = mix(s, (bakuhatu(5.0, 5060, 1.3), .34, .75), (bakuhatu(4.0, 5070, 1.1), .95, .5))
    jet = tvf(noise(s, 5080, .9), 170, np.interp(t, [0, .3, 1.4, s], [900, 3600, 2100, 900]), res=4) * wobble(s, 14, .5, 5081) * env(s, (0, 0), (.15, 1), (2.2, .7), (5, .4), (s, .0)) * 1.7
    drums = mix(s, *[(ohdaiko(1.6, 5090 + i, 60 - 2 * i), a, g) for i, (a, g) in enumerate(((0, 1.5), (.34, 1.0), (.62, .7), (.95, 1.1), (1.55, .7), (2.0, .6)))])
    gong = mix(s, (bell(82, 5.5, 5100, 2.6), .02, .65), (bell(123, 4.4, 5101, 1.9), .04, .35))
    return reverb(drive(squash(first + second + drums, .75) * 1.1 + jet + gong + hibiki(s, 5102) * env(s, (0, 0), (.3, 1), (s, .1)) * .6, 1.6) * env(s, (0, 1), (.12, 1), (.32, .7), (.4, 1), (2, .72), (5, .4), (s, .0)), 2.6, .2, hi=4000)


@sound('yoton.daifunka.hasira', ja='火の柱が吼える', en='The fire column roars', loop=True, dist=140)
def _(k):
    s = 5.0
    jet = tvf(noise(s, 5110, .9), 190, 1500 + 800 * wobble(s, 3, 1, 5111), res=4) * wobble(s, 15, .5, 5112) * 1.5
    return loop(drive(jet + awa(s, 9, 5113, 100, 340) * 1.2 + hibiki(s, 5114) * .7 + usu(s, 5115, 66, 6) * .35 + ishi(s, 22, 5116) * .5, 1.7), .6)


@sound('yoton.daifunka.dan', ja='火山弾が撃ち出される', en='A lava bomb is hurled out', var=3, dist=140)
def _(k):
    s = 1.5
    t = T(s)
    puff = bp(noise(s, 5130 + 9 * k, .6), 150, 1300) * hit(s, .003, .10) * 2.4 + sine(glide(s, 210 - 12 * k, 62, .06)) * hit(s, .002, .20) * 1.3
    fly = tvf(noise(s, 5133 + 9 * k, .7), 260, np.interp(t, [0, .2, s], [500, 1700, 700]), res=5) * wobble(s, 19, .7, 5134 + 9 * k) * env(s, (0, 0), (.16, .6), (.7, .35), (s, 0)) * 1.4
    return reverb(drive(puff + fly + awa(s, 7, 5135 + 9 * k) * hit(s, .02, .4), 1.7), 1.2, .14)


@sound('yoton.daifunka.chakudan', ja='火山弾が砕ける', en='A lava bomb smashes down', var=3, dist=90)
def _(k):
    s = 2.2
    t = T(s)
    beta = bp(noise(s, 5160 + 11 * k, .5), 190, 1500) * hit(s, .001, .055) * 2.6 + sine(glide(s, 260 - 20 * k, 70, .05)) * hit(s, .001, .15) * 1.2
    stone = ishi(s, np.interp(t, [0, .01, .15, .8, s], [0, 260, 80, 16, 0]), 5162 + 11 * k) * 1.1
    wet = awa(s, np.interp(np.linspace(0, 1, 9), [0, .2, 1], [20, 14, 3]), 5164 + 11 * k, 140, 460) * env(s, (0, .3), (.1, 1), (1.2, .4), (s, 0)) * 1.1
    return drive(squash(beta + stone, .8) + wet + juu(s, 5166 + 11 * k) * env(s, (0, 0), (.12, .7), (s, 0), curve=1.8) * .7, 1.9)


@sound('yoton.daifunka.kaminari', ja='噴煙に雷が走る', en='Lightning cracks in the plume', dist=160)
def _(k):
    s = 2.6
    t = T(s)
    snap = hp(noise(s, 5180), 1500) * hit(s, .0003, .02) * 1.6 + bp(noise(s, 5181, .3), 380, 3200) * hit(s, .0008, .07) * 1.8
    roll = tvf(noise(s, 5182, 1.1), 110, np.interp(t, [0, .3, s], [1700, 900, 260]), res=3) * wobble(s, 12, .8, 5183) * env(s, (0, 0), (.09, 1), (.8, .5), (s, 0)) * 2.2
    return reverb(drive(snap + roll + grains(s, np.interp(t, [0, .03, .4, s], [0, 180, 20, 0]), 5185, 700, 4200, (.001, .012)) * .7, 1.7), 2.2, .24)


@sound('yoton.daifunka.hieru', ja='熔岩が冷えて鳴る', en='Cooling lava ticks and hisses', dist=100)
def _(k):
    s = 3.6
    t = T(s)
    r = np.random.default_rng(5200)
    tick = mix(s, *[(modes(.35, np.array([1, 2.76, 5.4]) * r.uniform(420, 1300), [.10, .05, .02], [1, .5, .25], 5201 + i), r.uniform(.2, s - .4), r.uniform(.12, .5)) for i in range(26)])
    return reverb(juu(s, 5230) * swell(s, .3, 1.4, 1.8) * .9 + tick + usu(s, 5231, 58, 4) * swell(s, .7, 1.4, 1.6) * .5 + ishi(s, np.interp(t, [0, 2, s], [2, 12, 34]), 5232) * .5, 1.8, .2)


@sound('yoton.daifunka.kuzureru', ja='火山が内へ崩れる', en='The volcano falls into itself', dist=180)
def _(k):
    s = 5.4
    t = T(s)
    fall = ishi(s, np.interp(t, [0, .3, 1.4, 3.0, s], [20, 150, 190, 60, 0]), 5250, 200, 2200, .05) * 1.4
    grind = usu(s, 5252, 72, 9, 150, 1500) * env(s, (0, .3), (.8, 1), (2.6, .7), (s, 0)) * 1.4
    hits = mix(s, *[(thump(.9, 170 - 9 * i, 48, .06, .2), a, g) for i, (a, g) in enumerate(((.10, .9), (.7, .8), (1.15, 1.1), (1.75, 1.0), (2.5, .8), (3.2, .5)))])
    sigh = tvf(noise(s, 5254, .8), 200, np.interp(t, [0, 2, s], [600, 1500, 500]), res=3) * swell(s, .5, 1.6, 1.6) * 1.1
    return reverb(drive(squash(fall + grind + hits, .8) + sigh, 1.7) * env(s, (0, .6), (.4, 1), (3, .7), (s, 0)), 2.2, .2, hi=3000)


# ---------------------------------------------------------------- 熔岩大入道

BOIN = {'a': (640, 1080, 2350), 'o': (430, 780, 2250), 'u': (310, 860, 2150), 'n': (240, 900, 1900), 'e': (480, 1650, 2400)}


def koe(s, seed, pitch, vowels, grit=.6, size=.78):
    """岩の喉の声。pitch=[(秒, Hz)…] vowels=[(秒, 母音)…]。体が大きいので共鳴は size 倍に低い"""
    t = T(s)
    r = np.random.default_rng(seed)
    f = np.interp(t, [p[0] for p in pitch], [p[1] for p in pitch]) * (1 + .018 * np.sin(2 * np.pi * 4.6 * t) + .02 * (wobble(s, 9, 1, seed + 1) - .5))
    src = saw(f) + .55 * saw(f * .5) + .5 * saw(f * 1.006) + noise(s, seed + 2, .6) * .5
    # 砂利を噛む: 声帯の代わりに石が震える
    src = src * (1 - grit * .5 + grit * .5 * np.sin(2 * np.pi * (24 + 5 * np.sin(2 * np.pi * .8 * t)) * t + r.random() * 6)) + ishi(s, 60, seed + 3, 300, 1500, .02) * grit * .5
    out = 0
    for k, (g, w) in enumerate(((1.0, .20), (.75, .16), (.35, .14))):
        fc = np.interp(t, [v[0] for v in vowels], [BOIN[v[1]][k] * size for v in vowels])
        # 動く共鳴を、三つの帯の混ぜ方で近似する
        lo, hi = float(fc.min()), float(fc.max())
        if hi - lo < 30:
            out = out + bp(src, lo * (1 - w), lo * (1 + w)) * g
        else:
            m = (fc - lo) / (hi - lo)
            mid = (lo + hi) / 2
            a, b, c = np.clip(1 - 2 * m, 0, 1), 1 - np.abs(2 * m - 1), np.clip(2 * m - 1, 0, 1)
            out = out + (bp(src, lo * (1 - w), lo * (1 + w)) * a + bp(src, mid * (1 - w), mid * (1 + w)) * b + bp(src, hi * (1 - w), hi * (1 + w)) * c) * g
    return drive(out * 2.2, 2.2)


@sound('yoton.yougan_kyojin.numa', ja='熔岩の池が煮える', en='A lava pool simmers', loop=True, dist=40)
def _(k):
    s = 5.0
    return loop(awa(s, 8, 5300, 130, 460) * 1.1 + usu(s, 5302, 64, 3.5) * .35 + juu(s, 5303) * .22 + ishi(s, 7, 5304) * .4, .6)


@sound('yoton.yougan_kyojin.waku', ja='足元から熔岩が湧く', en='Lava wells up', dist=70)
def _(k):
    s = 2.6
    t = T(s)
    return reverb(drive(mix(s, (ohdaiko(1.5, 5310, 62), 0, 1.1), (awa(s, np.interp(np.linspace(0, 1, 9), [0, .3, 1], [26, 15, 6]), 5311, 120, 430) * env(s, (0, .4), (.15, 1), (1.6, .7), (s, 0)), 0, 1.4), (usu(s, 5312, 76, 8) * env(s, (0, 0), (.05, 1), (.9, .3), (s, 0)), 0, 1), (juu(s, 5313) * swell(s, .3, 1.5, 1.5), 0, .6)), 1.8), 1.5, .16)


@sound('yoton.yougan_kyojin.okiru', ja='大入道が身を起こす', en='The lava ogre hauls itself up', dist=110)
def _(k):
    s = 2.6
    t = T(s)
    splash = bp(noise(s, 5320, .5), 180, 2200) * hit(s, .02, .26) * 2.0 + awa(s, np.interp(np.linspace(0, 1, 9), [0, .3, 1], [24, 12, 2]), 5321, 110, 360) * env(s, (0, .3), (.1, 1), (1.4, .5), (s, 0)) * 1.2
    groan = koe(s, 5322, [(0, 62), (.25, 88), (.7, 74), (1.3, 58), (s, 52)], [(0, 'n'), (.25, 'o'), (.9, 'o'), (1.4, 'n'), (s, 'n')]) * env(s, (0, 0), (.12, 1), (.8, .9), (1.5, .3), (s, 0)) * 1.5
    return reverb(drive(squash(mix(s, (ohdaiko(1.6, 5325, 56), 0, 1.4), (splash, 0, 1), (usu(s, 5326, 70, 10) * env(s, (0, 0), (.05, 1), (1.0, .5), (s, 0)), 0, 1.1), (thump(.9, 160, 50, .05, .2), .42, 1.2)), .8) + groan, 1.7) + ishi(s, np.interp(t, [0, .1, .5, 1.2, s], [0, 90, 60, 24, 0]), 5328) * .6, 1.7, .16, hi=3200)


@sound('yoton.yougan_kyojin.akubi', ja='大入道が火の欠伸をする', en='The lava ogre yawns fire', dist=110)
def _(k):
    s = 2.3
    t = T(s)
    yawn = koe(s, 5330, [(0, 84), (.35, 118), (.9, 124), (1.3, 82), (s, 58)], [(0, 'u'), (.3, 'a'), (1.0, 'a'), (1.35, 'o'), (s, 'n')], .45) * env(s, (0, 0), (.25, .9), (.9, 1), (1.35, .5), (s, 0)) * 1.6
    fire = tvf(noise(s, 5331, .8), 190, np.interp(t, [0, .3, .5, 1.15, s], [300, 700, 2900, 2100, 400]), res=4) * wobble(s, 16, .5, 5332) * env(s, (0, 0), (.25, .1), (.42, 1), (1.1, .9), (1.4, .1), (s, 0)) * 1.7
    return reverb(drive(yawn + fire + awa(s, 9, 5333, 120, 380) * env(s, (0, 0), (.4, .7), (1.2, .5), (s, 0)), 1.6), 1.7, .17, hi=3600)


@sound('yoton.yougan_kyojin.furu', ja='大入道が拳を振りかぶる', en='The lava ogre winds up a fist', var=2, dist=70)
def _(k):
    s = 1.0
    grunt = koe(s, 5340 + 7 * k, [(0, 70), (.3, 96 - 8 * k), (.55, 104), (s, 70)], [(0, 'n'), (.3, 'n'), (.5, 'u'), (s, 'u')], .7) * env(s, (0, 0), (.1, .5), (.42, .6), (.56, 1), (s, 0)) * 1.4
    return drive(grunt + usu(s, 5341 + 7 * k, 88, 13, 200, 1900) * swell(s, .5, 1.4, 1.6) * .8 + tvf(noise(s, 5342 + 7 * k, .7), 200, np.interp(T(s), [0, .5, .62, s], [300, 500, 1900, 500]), res=3) * env(s, (0, 0), (.45, .1), (.62, 1), (s, 0)) * .9, 1.7)


@sound('yoton.yougan_kyojin.kobushi', ja='岩の拳が地を割る', en='A stone fist splits the ground', var=2, dist=90)
def _(k):
    s = 2.2
    t = T(s)
    head = bp(noise(s, 5350 + 9 * k, .5), 190, 1700) * hit(s, .0008, .05) * 3.0 + sine(glide(s, 250 - 20 * k, 58, .06)) * hit(s, .001, .24) * 1.5
    crack = grains(s, np.interp(t, [0, .01, .2, .7, s], [0, 380, 110, 20, 0]), 5351 + 9 * k, 400, 3400, (.002, .02)) * 1.0
    return reverb(drive(squash(head + crack + ohdaiko(s, 5352 + 9 * k, 58) * .9, .75) * 1.1 + awa(s, np.interp(np.linspace(0, 1, 9), [0, .2, 1], [20, 10, 1]), 5353 + 9 * k, 130, 420) * env(s, (0, 0), (.08, 1), (1.0, .3), (s, 0)), 2.0) + ishi(s, np.interp(t, [0, .1, .5, 1.4, s], [0, 90, 60, 14, 0]), 5354 + 9 * k) * .6, 1.4, .13)


@sound('yoton.yougan_kyojin.haku', ja='大入道が熔岩を吐く', en='The lava ogre hawks and spits lava', dist=70)
def _(k):
    s = 1.5
    t = T(s)
    # かーっ…
    hawk = (koe(s, 5360, [(0, 60), (.4, 78), (s, 60)], [(0, 'a'), (.45, 'a'), (s, 'a')], 1.0) * .8 + bp(noise(s, 5361, .3), 700, 2600) * (.5 + .5 * np.sin(2 * np.pi * 31 * t)) * .9) * env(s, (0, 0), (.06, .5), (.42, 1), (.47, 0), (s, 0))
    # …ぺっ
    r = 1.0
    spit = bp(noise(r, 5362, .4), 260, 2600) * hit(r, .001, .06) * 2.4 + sine(glide(r, 330, 90, .05)) * hit(r, .001, .12) * 1.2 + awa(r, 12, 5363, 200, 600) * hit(r, .02, .3) * .9 + tvf(noise(r, 5364, .7), 260, np.interp(T(r), [0, .1, r], [900, 2200, 600]), res=4) * hit(r, .03, .3) * .9
    return drive(mix(s, (hawk, 0, 1), (spit, .5, 1)), 1.8)


@sound('yoton.yougan_kyojin.chakudan', ja='熔岩の塊が弾ける', en='A gob of lava bursts', var=3, dist=60)
def _(k):
    s = 1.5
    t = T(s)
    beta = bp(noise(s, 5370 + 11 * k, .5), 210, 1700) * hit(s, .001, .045) * 2.4 + sine(glide(s, 300 - 22 * k, 84, .045)) * hit(s, .001, .12) * 1.1
    wet = awa(s, np.interp(np.linspace(0, 1, 9), [0, .2, 1], [22, 11, 2]), 5371 + 11 * k, 170, 540) * env(s, (0, .3), (.08, 1), (.9, .3), (s, 0)) * 1.1
    return drive(beta + ishi(s, np.interp(t, [0, .01, .12, .6, s], [0, 160, 50, 10, 0]), 5372 + 11 * k) * .8 + wet + juu(s, 5373 + 11 * k) * env(s, (0, 0), (.1, .6), (s, 0), curve=1.8) * .6, 1.8)


@sound('yoton.yougan_kyojin.ikari', ja='大入道の堪忍袋が切れる', en='The lava ogre loses its temper', dist=100)
def _(k):
    s = 1.6
    growl = koe(s, 5380, [(0, 58), (.5, 70), (1.0, 92), (1.3, 122), (s, 128)], [(0, 'n'), (.7, 'n'), (1.1, 'u'), (1.35, 'o'), (s, 'o')], 1.0) * env(s, (0, 0), (.15, .7), (1.0, .9), (1.32, 1.1), (s, 0)) * 1.6
    boil = awa(s, np.interp(np.linspace(0, 1, 9), [0, 1], [5, 46]), 5381, 160, 620) * swell(s, .85, 1.6, 1.6) * 1.2
    kettle = sine(np.interp(T(s), [0, .5, 1.3, s], [700, 760, 1500, 1620])) * wobble(s, 26, .4, 5382) * swell(s, .86, 2.4, 1.4) * .16  # 茶釜が鳴る
    return reverb(drive(growl + boil + kettle + usu(s, 5383, 66, 12) * swell(s, .8, 1.4, 1.6) * .8, 1.8), 1.4, .13)


@sound('yoton.yougan_kyojin.jidanda', ja='大入道が地団駄を踏む', en='The lava ogre pounds the ground', dist=80)
def _(k):
    s = 1.2
    return drive(squash(ohdaiko(s, 5390, 60) * 1.3 + bp(noise(s, 5391, .5), 200, 1500) * hit(s, .001, .05) * 2.2, .8) + ishi(s, np.interp(T(s), [0, .02, .3, s], [0, 150, 40, 0]), 5392) * .8, 1.8)


@sound('yoton.yougan_kyojin.funka', ja='大入道の頭が噴火する', en="The lava ogre's head erupts", dist=130)
def _(k):
    s = 2.8
    # 茶釜の蓋が飛ぶ「すぽん」のあとに、噴く
    pon = sine(glide(s, 210, 520, .05)) * hit(s, .001, .07) * 1.3 + bp(noise(s, 5400, .3), 500, 2600) * hit(s, .0005, .02) * 1.6
    jet = tvf(noise(s, 5401, .8), 200, np.interp(T(s), [0, .15, 1.1, s], [800, 3000, 1800, 500]), res=4) * wobble(s, 15, .5, 5402) * env(s, (0, 0), (.08, 1), (1.1, .7), (s, 0)) * 1.7
    moan = koe(s, 5403, [(0, 90), (.2, 120), (1.1, 104), (s, 60)], [(0, 'o'), (1.1, 'o'), (s, 'n')], .8) * env(s, (0, 0), (.1, 1), (1.1, .7), (s, 0)) * .9
    beats = mix(s, *[(bakuhatu(1.0, 5405 + 9 * i, .5), .04 + .2 * i, .6) for i in range(6)])
    return reverb(drive(squash(pon + beats, .8) + jet + moan, 1.7), 1.6, .15, hi=3800)


@sound('yoton.yougan_kyojin.ibiki', ja='大入道が鼾をかく', en='The lava ogre snores', dist=50)
def _(k):
    s = 1.9
    t = T(s)
    inn = koe(s, 5450, [(0, 46), (.7, 58), (s, 50)], [(0, 'n'), (.5, 'o'), (s, 'n')], 1.0) * (.35 + .65 * np.abs(np.sin(2 * np.pi * 13 * t))) * env(s, (0, 0), (.1, .5), (.72, 1), (.86, 0), (s, 0)) * 1.6
    out = tvf(noise(s, 5451, .5), 200, np.interp(t, [0, 1.0, 1.3, s], [400, 500, 1200, 400]), res=5) * env(s, (0, 0), (.95, 0), (1.2, .7), (s, 0)) * 1.0
    return reverb(drive(inn + out, 1.6), 1.1, .10)


@sound('yoton.yougan_kyojin.chouchin', ja='熔岩の鼻提灯が割れる', en='A lava snot bubble pops', dist=40)
def _(k):
    s = 1.2
    pop = sine(glide(s, 380, 980, .03)) * hit(s, .001, .035) * 1.2 + bp(noise(s, 5460, .2), 900, 4200) * hit(s, .0005, .016) * 1.5
    nga = koe(s, 5461, [(0, 80), (.12, 80), (.22, 112), (.5, 74), (s, 60)], [(0, 'n'), (.12, 'n'), (.24, 'a'), (.6, 'n'), (s, 'n')], .8) * env(s, (0, 0), (.13, 0), (.2, 1), (.45, .5), (s, 0)) * 1.4
    return drive(pop + nga + awa(s, 10, 5462, 260, 700) * hit(s, .02, .3) * .5, 1.6)


@sound('yoton.yougan_kyojin.nemuru', ja='大入道が寝床へ沈む', en='The lava ogre sinks back to bed', dist=80)
def _(k):
    s = 3.8
    t = T(s)
    mumble = koe(s, 5470, [(0, 74), (.45, 100), (.9, 72), (1.5, 82), (2.0, 60), (s, 48)], [(0, 'u'), (.4, 'a'), (.9, 'n'), (1.4, 'o'), (1.9, 'n'), (s, 'n')], .7) * env(s, (0, 0), (.3, 1), (.8, .4), (1.4, .7), (2.1, .3), (s, 0)) * 1.4
    sink = awa(s, np.interp(np.linspace(0, 1, 9), [0, .4, .9, 1], [3, 9, 24, 4]), 5471, 90, 340) * env(s, (0, .1), (1.6, .7), (3.2, 1), (s, 0)) * 1.3
    return reverb(drive(mumble + sink + usu(s, 5472, 58, 5) * swell(s, .6, 1.5, 1.5) * .8 + juu(s, 5473) * swell(s, .85, 2, 1.2) * .7, 1.6), 1.7, .17, hi=3000)


# ---------------------------------------------------------------- 熔岩弾

@sound('yoton.yougandan.niru', ja='腹の底で熔岩が煮える', en='Lava boils in the belly', dist=20)
def _(k):
    s = .75
    t = T(s)
    gulp = sine(np.interp(t, [0, .10, .22, .4, s], [150, 96, 190, 120, 90])) * env(s, (0, 0), (.03, 1), (.2, .8), (.42, .2), (s, 0)) * .9
    return drive(gulp + awa(s, np.array([10., 34., 16.]), 5500, 190, 640) * env(s, (0, .2), (.22, 1), (s, 0)) * 1.6 + bp(noise(s, 5502, .5), 300, 1900) * swell(s, .22, 1.5, 2.0) * .8, 1.7)


@sound('yoton.yougandan.haku', ja='熔岩を吐く', en='Lava is spat out', var=3, dist=40)
def _(k):
    s = .8
    q = 5510 + 9 * k
    # 唇をこじ開ける湿った破裂 → 粘る糸
    pu = bp(noise(s, q, .35), 320, 2900) * hit(s, .0012, .045) * 2.6 + sine(glide(s, 360 - 24 * k, 104, .05)) * hit(s, .0015, .11) * 1.3
    beta = awa(s, np.array([34., 22., 6.]), q + 1, 240, 820) * hit(s, .012, .24) * 1.5
    breath = tvf(noise(s, q + 2, .6), 280, np.interp(T(s), [0, .06, .3, s], [800, 2700, 1200, 500]), res=4) * hit(s, .012, .20) * 1.1
    return drive(squash(pu + beta, .8) + breath + juu(s, q + 3) * hit(s, .03, .16) * .5, 1.9)


@sound('yoton.yougandan.tobu', ja='熔岩の塊が唸って飛ぶ', en='A gob of lava rumbles past', loop=True, dist=24)
def _(k):
    s = 1.4
    return loop(tvf(noise(s, 5545, .8), 240, 1100 + 300 * wobble(s, 5, 1, 5546), res=4) * wobble(s, 13, .7, 5547) * 1.4 + awa(s, 12, 5548, 200, 560) * .8 + juu(s, 5549) * .28, .25)


@sound('yoton.yougandan.chakudan', ja='熔岩の塊がべちゃりと潰れる', en='A gob of lava splats', var=3, dist=60)
def _(k):
    s = 1.3
    t = T(s)
    q = 5560 + 11 * k
    slap = bp(noise(s, q, .4), 420, 2600) * hit(s, .0008, .032) * 2.6 + bp(noise(s, q + 1, .8), 170, 760) * hit(s, .002, .10) * 2.0 + sine(glide(s, 230 - 16 * k, 74, .05)) * hit(s, .001, .13) * 1.1
    goo = awa(s, np.array([44., 26., 12., 3.]), q + 2, 210, 760) * env(s, (0, .5), (.05, 1), (.6, .5), (s, 0)) * 1.4
    kara = ishi(s, np.interp(t, [0, .01, .14, .5, s], [0, 120, 46, 8, 0]), q + 3, 340, 2800) * .7
    return drive(squash(slap + goo, .8) + kara + juu(s, q + 4) * env(s, (0, 0), (.07, .8), (s, 0), curve=1.7) * .8, 1.8)


@sound('yoton.yougandan.damari', ja='熔岩だまりがぼこぼこ煮える', en='A lava puddle blubs', loop=True, dist=16)
def _(k):
    s = 2.6
    return loop(awa(s, 7, 5600, 210, 620) * 1.6 + juu(s, 5602) * .30 + ishi(s, 4, 5603) * .3 + bp(noise(s, 5604, .8), 240, 900) * wobble(s, 4, .7, 5605) * .25, .4)


@sound('yoton.yougandan.haneru', ja='熔岩だまりが跳ね上がる', en='The lava puddle leaps up', var=2, dist=70)
def _(k):
    s = 1.6
    q = 5610 + 13 * k
    # どぼん。沈んで、上がって、ばらばらと落ちる
    dobo = sine(glide(s, 320 - 30 * k, 78, .09)) * hit(s, .002, .26) * 1.5 + bp(noise(s, q, .6), 200, 1700) * hit(s, .002, .10) * 2.3
    up = tvf(noise(s, q + 1, .6), 260, np.interp(T(s), [0, .07, .22, s], [500, 900, 2900, 600]), res=5) * env(s, (0, 0), (.06, .3), (.18, 1), (.6, .2), (s, 0)) * 1.3
    fall = mix(s, *[(bp(noise(.14, q + 5 + i, .4), 380, 2400) * hit(.14, .001, .03), .55 + .11 * i + .05 * (i % 3), .9 - .08 * i) for i in range(7)])
    return drive(squash(dobo + up, .8) + fall + awa(s, np.array([30., 24., 12., 3.]), q + 3, 170, 560) * hit(s, .02, .7) * 1.3, 1.9)


# ---------------------------------------------------------------- 地獄釜

def tetsu(s, seed, base=150, tau=.7, hard=1.0):
    """厚い鋳鉄を叩いた音。ごわん、と短く濁る"""
    return metal(s, base, seed, tau, .55 * hard, 9) * .8 + metal(s, base * 1.93, seed + 1, tau * .4, .5 * hard, 7) * .35 + bp(noise(s, seed + 2, .4), 300, 2600) * hit(s, .0008, .02) * 1.2 * hard


def ki(s, seed, f=150):
    """分厚い木の蓋が当たる音"""
    return sine(glide(s, f * 1.5, f, .02)) * hit(s, .0008, .07) * 1.2 + sine(glide(s, f * 2.9, f * 2.76, .02)) * hit(s, .0008, .035) * .5 + bp(noise(s, seed, .5), 260, 1900) * hit(s, .0006, .022) * 1.8


@sound('yoton.jigokugama.sizumu', ja='地面が沈む', en='The ground caves in', dist=70)
def _(k):
    s = 1.5
    t = T(s)
    suck = tvf(noise(s, 5701, .8), 160, np.interp(t, [0, .3, .8, s], [1600, 700, 260, 180]), res=4) * env(s, (0, 0), (.06, 1), (.5, .6), (s, 0)) * 1.3
    return reverb(drive(mix(s, (ohdaiko(1.2, 5702, 56), 0, 1.0), (suck, 0, 1), (usu(s, 5703, 66, 11) * env(s, (0, 0), (.08, 1), (.8, .5), (s, 0)), 0, 1.1)) + ishi(s, np.interp(t, [0, .08, .5, s], [0, 80, 50, 0]), 5704, 260, 2200) * .8, 1.7), 1.2, .12)


@sound('yoton.jigokugama.agaru', ja='大釜がせり上がる', en='A great cauldron grinds up from the earth', dist=110)
def _(k):
    s = 2.2
    t = T(s)
    suri = tvf(noise(s, 5711, .7), 320, np.interp(t, [0, .45, .6, s], [900, 2400, 700, 300]), res=6) * wobble(s, 17, .6, 5712) * env(s, (0, 0), (.05, .8), (.42, 1), (.52, 0), (s, 0)) * 1.4
    return reverb(drive(squash(mix(s, (usu(s, 5713, 60, 13) * env(s, (0, .3), (.4, 1), (.6, .3), (1.2, 0), (s, 0)), 0, 1.3), (suri, 0, 1), (ohdaiko(1.5, 5714, 62), .44, .8), (tetsu(1.7, 5715, 118, 1.0, 1.4), .44, 1.7)), .7), 1.6) + ishi(s, np.interp(t, [0, .3, .5, 1.0, s], [30, 90, 70, 10, 0]), 5716) * .6, 1.8, .18, hi=3000)


@sound('yoton.jigokugama.me', ja='釜の鬼が目を開く', en='The demons on the cauldron wake', dist=90)
def _(k):
    s = 2.4
    kata = mix(s, *[(tetsu(.5, 5720 + 3 * i, 260 + 40 * i, .12, 1.3), 0 + .075 * i, 1.7) for i in range(3)])
    warau = sum(koe(s, 5730 + 7 * i, [(0, p), (.40, p * 1.10), (.75, p), (1.2, p * .92), (1.7, p * .8), (s, p * .7)], [(0, 'o'), (.3, 'a'), (1.4, 'o'), (s, 'n')]) for i, p in enumerate((58, 87, 71)))
    gate = np.clip(.30 + .85 * np.sin(2 * np.pi * 4.3 * np.maximum(0, T(s) - .30)), 0, 1)
    return reverb(drive(kata + warau * gate * env(s, (0, 0), (.28, 0), (.40, 1), (1.3, .8), (2.0, .2), (s, 0)) * .85, 1.7), 2.0, .22, hi=2800)


@sound('yoton.jigokugama.guttu', ja='大釜がぐつぐつ煮える', en='The cauldron boils', loop=True, dist=60)
def _(k):
    s = 3.2
    return loop(awa(s, 13, 5740, 110, 420) * 1.6 + juu(s, 5741) * .22 + bp(noise(s, 5742, .8), 120, 480) * wobble(s, 3, .5, 5743) * .6 + usu(s, 5744, 64, 4) * .25, .5)


@sound('yoton.jigokugama.te', ja='鬼の手が縁を越えて伸びる', en='A demon arm reaches over the rim', var=2, dist=60)
def _(k):
    s = 1.0
    q = 5750 + 11 * k
    kusari = mix(s, *[(tetsu(.2, q + i, 420 + 60 * (i % 3), .05, 1.2), .03 + .062 * i + .01 * (i % 2), .30 + .05 * i) for i in range(6)])
    return drive(whoosh(s, q + 8, 180, 900, .38) * 1.2 + thump(s, 150, 80, .03, .06) * .7 + awa(s, 20, q + 9, 140, 480) * env(s, (0, 1), (.4, .4), (s, 0)) + kusari + juu(s, q + 10) * swell(s, .3, 1.5, 2) * .4, 1.6)


@sound('yoton.jigokugama.tukamu', ja='鬼の手が掴む', en='A demon hand clamps shut', var=2, dist=60)
def _(k):
    s = 1.0
    q = 5770 + 11 * k
    return reverb(drive(squash(thump(s, 170, 58, .04, .14) * 1.4 + tetsu(s, q, 128 + 10 * k, .22, 1.2) * 1.2 + bp(noise(s, q + 4, .5), 260, 1700) * hit(s, .001, .05) * 1.6, .8) + juu(s, q + 5) * env(s, (0, 0), (.04, 1), (s, 0), curve=1.8), 1.8), .8, .10)


@sound('yoton.jigokugama.futa', ja='大蓋が閉まる', en='The great lid slams shut', dist=110)
def _(k):
    s = 2.0
    return reverb(drive(squash(mix(s, (ki(.8, 5790, 92), 0, 1.7), (ohdaiko(1.5, 5791, 58), 0, 1.4), (tetsu(1.8, 5792, 104, .8), .004, 1.3), (ki(.4, 5794, 128), .13, .7), (ki(.3, 5795, 140), .20, .35)), .75), 1.7), 1.7, .18, hi=3200)


@sound('yoton.jigokugama.fuki', ja='蓋の隙間から噴く', en='Steam screams from under the lid', dist=80)
def _(k):
    # 蓋が閉まってから爆ぜる直前まで、上ずっていく
    s = 1.2
    t = T(s)
    up = np.interp(t, [0, .5, 1.05, s], [500, 900, 2300, 2700])
    return reverb(drive(tvf(noise(s, 5801, .5), up * .7, up * 1.7, res=5) * env(s, (0, 0), (.15, .3), (1.05, 1), (1.12, .9), (s, 0)) * 1.2 + sine(up * .62 * (1 + .012 * np.sin(2 * np.pi * 23 * t))) * env(s, (0, 0), (.4, .05), (1.05, .30), (s, 0)) + awa(s, np.array([10., 20., 40.]), 5802, 120, 460) * 1.2 * env(s, (0, .4), (1.05, 1), (s, 0)), 1.5), .8, .08)


@sound('yoton.jigokugama.gata', ja='蓋ががたりと跳ねる', en='The lid rattles', var=3, dist=70)
def _(k):
    s = .8
    q = 5810 + 9 * k
    return drive(squash(mix(s, (ki(.4, q, 118 + 9 * k), 0, 1.0), (tetsu(.6, q + 1, 170 + 14 * k, .14, 1.2), .012, .9), (ki(.3, q + 4, 150), .075, .6), (tetsu(.3, q + 5, 230, .06), .08, .4), (juu(.6, q + 6) * hit(.6, .02, .2), .01, .8)), .8), 1.7)


@sound('yoton.jigokugama.bakuha', ja='地獄の釜の蓋が開く', en="Hell's cauldron blows its lid", dist=160)
def _(k):
    s = 3.4
    t = T(s)
    gobo = awa(s, np.interp(np.linspace(0, 1, 9), [0, .2, 1], [50, 26, 2]), 5830, 90, 380) * env(s, (0, .6), (.1, 1), (1.6, .4), (s, 0)) * 1.4
    return reverb(drive(squash(mix(s, (bakuhatu(s, 5831, 1.25), 0, 1.5), (ohdaiko(2.0, 5832, 46), 0, 1.5), (tetsu(3.0, 5833, 78, 1.5), .012, 1.5), (ki(.7, 5836, 80), .01, 1.0), (gobo, 0, 1)), .65) + ishi(s, np.interp(t, [0, .2, .7, 1.8, s], [0, 80, 60, 14, 0]), 5837) * .6 + juu(s, 5838) * env(s, (0, 0), (.3, .7), (1.8, .3), (s, 0)) * .7, 1.7), 2.6, .20, hi=3000)


@sound('yoton.jigokugama.futa_otiru', ja='落ちた大蓋がわんわんと回る', en='The great lid lands and spins to rest', dist=90)
def _(k):
    s = 2.6
    # 銭のように回り、間が詰まって、ぱたりと止む
    at, gap, L = 0.30, .22, []
    while gap > .034:
        L.append((at, gap))
        at += gap
        gap *= .86
    wan = mix(s, *[(ki(.3, 5850 + i, 130 + 3.0 * i) + tetsu(.3, 5880 + i, 180 + 4 * i, .10) * .6, a, .30 + 1.6 * g) for i, (a, g) in enumerate(L) if a < s - .3])
    return reverb(drive(squash(mix(s, (ki(.8, 5846, 84), 0, 1.6), (ohdaiko(1.3, 5847, 60), 0, 1.1), (tetsu(1.2, 5848, 120, .4), 0, .9)), .8) + wan + ishi(s, np.interp(T(s), [0, .02, .4, s], [0, 70, 6, 0]), 5849) * .6, 1.6), 1.2, .12)


@sound('yoton.jigokugama.kaeru', ja='大釜が土へ帰る', en='The cauldron sinks back into the earth', dist=80)
def _(k):
    s = 2.0
    t = T(s)
    tameiki = koe(s, 5871, [(0, 66), (.4, 60), (s, 44)], [(0, 'a'), (.6, 'o'), (s, 'n')]) * env(s, (0, 0), (.15, .8), (.7, .5), (1.4, 0), (s, 0))
    return reverb(drive(usu(s, 5872, 58, 9) * env(s, (0, 0), (.2, 1), (1.3, .7), (s, 0)) * 1.3 + tameiki + tvf(noise(s, 5873, .7), 140, 700, res=4) * swell(s, .8, 1.5, 1.5) + ishi(s, np.interp(t, [0, .3, 1.4, s], [0, 40, 30, 0]), 5874, 240, 1900) * .6, 1.6), 1.4, .14)
