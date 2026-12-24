"""忍具・巻物・薬"""
from dsp import *
from nksound import sound
from parts import *


def steel(s, base, seed, tau=.12, bright=1.1):
    """小さな刃の鳴り"""
    return metal(s, base, seed, tau, bright, 6)


def cloth(s, seed, lo=300, hi=2600):
    return bp(noise(s, seed, .3), lo, hi) * swell(s, .4, 1.4, 1.8) * wobble(s, 22, .5, seed + 1)


def unroll(s, seed, rate=260):
    """巻紙が走る: 紙の擦れ＋芯の木が転がるコトコト"""
    e = env(s, (0, .2), (.12 * s, 1), (.8 * s, .75), (s, 0))
    ticks = [(wood(.1, 420 + 60 * (i % 3), seed + 20 + i, .018), .04 + (i / 9) ** .8 * s * .8, .34) for i in range(9)]
    return paper(s, seed, rate, 6200) * e * 1.1 + mix(s, *ticks)


# ---------------------------------------------------------------- 投げる
@sound('item.kunai_throw', ja='クナイを投げる', en='Kunai thrown', var=3, vol=.8, dist=20)
def _(k):
    s = .34
    return whoosh(s, 4100 + k * 7, 700 + 60 * k, 4200, .10, .3, .5) + mix(s, (cloth(.2, 4105 + k), 0, .35), (steel(.25, 2300 + 90 * k, 4108 + k, .05), .03, .18))


@sound('item.shuriken_throw', ja='手裏剣が唸る', en='Shuriken whir', var=3, vol=.8, dist=20)
def _(k):
    s = .42
    spin = whoosh(s, 4120 + k * 7, 900, 5200, .26, .2, .6) * (.55 + .45 * np.sin(2 * np.pi * (44 + 3 * k) * T(s)) ** 2)
    return spin * 1.2 + mix(s, (steel(.3, 2900 + 80 * k, 4128 + k, .07), .01, .16))


@sound('item.needle_throw', ja='千本が走る', en='Needles hiss past', var=3, vol=.65, dist=16)
def _(k):
    s = .26
    return whoosh(s, 4140 + k * 7, 2400, 9000, .22, .08, .5, 3, 3) + mix(s, *[(steel(.12, 5200 + 300 * i, 4150 + k * 5 + i, .02), .012 * i, .12) for i in range(3)])


@sound('item.fan_ready', ja='忍具を扇に開く', en='Tools fanned out', var=2, vol=.55, dist=10)
def _(k):
    s = .3
    return mix(s, *[(steel(.18, 2500 + 260 * i, 4160 + 9 * k + i, .035) + bp(noise(.18, 4170 + i), 2500, 9000) * hit(.18, .0004, .004) * .6, .042 * i, .55 + .1 * i) for i in range(4)])


@sound('item.ball_throw', ja='玉を放る', en='Ball tossed', var=2, vol=.65, dist=14)
def _(k):
    s = .3
    return whoosh(s, 4180 + k * 5, 320, 1700, .12, .5, .3) + cloth(s, 4185 + k) * .4


@sound('item.bakufu_throw', ja='札が舞う', en='Paper tag flutters', var=2, vol=.7, dist=16)
def _(k):
    s = .42
    x = T(s)
    flap = bp(noise(s, 4190 + k), 700, 6500) * (np.maximum(0, np.sin(2 * np.pi * (26 * x - 14 * x * x))) ** 3) * env(s, (0, 1), (s, 0))
    return flap * 1.5 + whoosh(s, 4193 + k, 500, 2600, .2, .3, .3) * .6


@sound('item.makibishi_throw', ja='撒菱を撒く', en='Caltrops scattered', var=2, vol=.75, dist=16)
def _(k):
    s = .4
    return whoosh(s, 4200 + k, 380, 2200, .25, .4, .3) * .6 + grains(s, env(s, (0, 260), (s, 40)), 4205 + k, 2400, 8800, (.003, .016), (.3, 1), 5) * .6


@sound('item.makibishi_land', ja='撒菱が転がる', en='Caltrops clatter', var=3, vol=.8, dist=18)
def _(k):
    s = .65
    r = rng(4210 + k)
    hits = [(steel(.16, r.uniform(2100, 4400), 4211 + k * 13 + i, .024) + wood(.16, 600 * r.uniform(.8, 1.3), 4240 + i, .012) * .5, .42 * (i / 13) ** 1.5 + r.uniform(0, .02), .9 * .9 ** i) for i in range(13)]
    return mix(s, (hits[0][0], 0, .9), *hits)


@sound('item.makibishi_step', ja='撒菱を踏み抜く', en='Caltrop pierces a foot', var=2, vol=.85, dist=18)
def _(k):
    s = .28
    return smack(s, 4260 + k, 700, 4600, .010) * .8 + thump(s, 260, 130, .02, .03) * .6 + mix(s, (steel(.2, 3100, 4263 + k, .03), .008, .4))


# ---------------------------------------------------------------- 当たる・刺さる
@sound('item.blade_hit', ja='刃が突き立つ', en='Blade bites', var=3, vol=.95, dist=24)
def _(k):
    s = .32
    return smack(s, 4300 + k * 3, 500, 5200, .016) * 1.2 + thump(s, 230, 120, .015, .022) * .30 + bp(noise(s, 4302 + k, .4), 380, 1900) * hit(s, .001, .045) * 1.6 + bp(noise(s, 4304 + k), 1800, 6500) * hit(s, .002, .035) * .8 + mix(s, (steel(.25, 2700 + 120 * k, 4305 + k, .05), .002, .35))


@sound('item.needle_hit', ja='千本が刺さる', en='Needle pierces', var=3, vol=.7, dist=18)
def _(k):
    s = .16
    return smack(s, 4320 + k * 3, 1500, 8000, .005) * .9 + thump(s, 420, 240, .01, .016) * .4 + steel(s, 5200 + 200 * k, 4323 + k, .02) * .25


@sound('item.needle_bind', ja='急所を縫われた', en='Pressure points pinned', vol=.85, dist=20)
def _(k):
    s = .7
    return mix(s, (smack(.2, 4330, 1200, 6000, .006), 0, .8), (steel(.6, 1480, 4331, .22), .01, .55), (thump(.4, 150, 70, .03, .07), .0, .7)) + reverb(steel(s, 2220, 4333, .16) * .25, .5, .3, tail=False)


@sound('item.stick', ja='刃が突き刺さる', en='Blade sticks fast', var=3, vol=.85, dist=22)
def _(k):
    s = .5
    t = T(s)
    hum = steel(s, 1500 + 130 * k, 4340 + k, .11, .9) * (.6 + .4 * np.sin(2 * np.pi * 31 * t))      # 刺さった刃の震え
    return wood(s, 300 + 24 * k, 4343 + k, .035) + smack(s, 4346 + k, 900, 6000, .006) * .7 + hum * .42


@sound('item.needle_stick', ja='千本が立つ', en='Needle quivers', var=3, vol=.6, dist=14)
def _(k):
    s = .3
    return wood(s, 900 + 60 * k, 4350 + k, .012) * .6 + steel(s, 4300 + 170 * k, 4353 + k, .06) * .5


@sound('item.clink', ja='刃が弾かれる', en='Blade glances off', var=3, vol=.9, dist=26)
def _(k):
    s = .7
    return steel(s, 2050 + 170 * k, 4360 + k, .24, 1.3) * .8 + smack(s, 4363 + k, 2400, 11000, .004) * .8 + grains(s, env(s, (0, 260), (.12, 0), (s, 0)), 4366 + k, 4000, 12000, (.0006, .003)) * .5


@sound('item.pickup', ja='忍具を拾う', en='Tool retrieved', var=2, vol=.5, dist=8)
def _(k):
    s = .24
    return cloth(s, 4370 + k, 500, 4200) * .6 + mix(s, (steel(.2, 2600 + 200 * k, 4373 + k, .035), .06, .5))


# ---------------------------------------------------------------- 大風車
@sound('item.windmill_open', ja='大風車が開く', en='Great shuriken unfolds', vol=.9, dist=18)
def _(k):
    s = .75
    clack = [(metal(.5, 620 + 70 * i, 4400 + i, .11, .8) * .7 + wood(.5, 340 + 30 * i, 4410 + i, .025) + smack(.5, 4420 + i, 900, 5000, .006) * .6, .02 + .085 * i, .6 + .12 * i) for i in range(4)]
    return mix(s, *clack) + mix(s, (metal(.5, 1240, 4430, .2, 1.2), .30, .35))


@sound('item.windmill_throw', ja='大風車を放つ', en='Great shuriken hurled', vol=1, dist=36)
def _(k):
    s = .8
    x = T(s)
    beat = .5 + .5 * np.sin(2 * np.pi * (11 * x + 5 * x * x)) ** 2
    return whoosh(s, 4440, 160, 1500, .26, 1.0, .35) * beat * 1.3 + metal(s, 520, 4443, .3, .7) * .22 + cloth(s, 4446) * .3


@sound('item.windmill_spin', ja='大風車が唸る', en='Great shuriken howls', var=3, vol=.8, dist=36)
def _(k):
    s = .36
    x = T(s)
    e = swell(s, .45, 1.5, 1.5)
    beat = np.abs(np.sin(2 * np.pi * 9 * x)) ** 1.4
    return (tvf(noise(s, 4450 + k, .4), 260, 1500, res=7) * 1.5 + bp(noise(s, 4453 + k), 2500, 6500) * .3) * beat * e + metal(s, 610 + 20 * k, 4456 + k, .3, .6) * e * .12


@sound('item.windmill_cut', ja='大風車が斬り裂く', en='Great shuriken slices', var=3, vol=1, dist=32)
def _(k):
    s = .45
    return smack(s, 4470 + k, 420, 5600, .016) + thump(s, 180, 72, .03, .06) * .8 + whoosh(s, 4473 + k, 900, 4400, .16, .3, .4) * .7 + metal(s, 980 + 60 * k, 4476 + k, .12, 1.1) * .35


@sound('item.windmill_clang', ja='大風車が壁に弾かれる', en='Great shuriken clangs', vol=1, dist=48)
def _(k):
    s = 1.3
    return reverb(metal(s, 700, 4480, .5, 1.2) * .9 + smack(s, 4482, 1200, 9000, .008) + thump(s, 200, 90, .02, .05) * .7 + grains(s, env(s, (0, 500), (.25, 0), (s, 0)), 4485, 3000, 12000, (.0006, .004)) * .5, .6, .14)


@sound('item.windmill_catch', ja='大風車を受け止める', en='Great shuriken caught', vol=.95, dist=20)
def _(k):
    s = .6
    return smack(s, 4490, 300, 2600, .02) + thump(s, 190, 85, .03, .06) * .8 + metal(s, 640, 4492, .13, .8) * .6 + mix(s, (wood(.3, 330, 4494, .03), .05, .6), (cloth(.3, 4496), .03, .5))


# ---------------------------------------------------------------- 爆符・玉
@sound('item.bakufu_stick', ja='札を貼る', en='Tag slapped on', var=2, vol=.85, dist=16)
def _(k):
    s = .3
    return smack(s, 4500 + k, 450, 3600, .012) + paper(s, 4502 + k, 240) * .5 + wood(s, 380, 4505 + k, .014) * .4


@sound('item.bakufu_fuse', ja='爆符が燃える', en='Paper bomb burns', vol=.85, dist=28)
def _(k):
    s = 2.2
    up = env(s, (0, .55), (.1, .8), (1.6, 1), (2.1, 1.25), (s, 0))
    hiss = tvf(noise(s, 4510), 2200, 9500) * wobble(s, 30, .6, 4511) * .5
    crackle = grains(s, env(s, (0, 45), (1.4, 90), (s, 220)), 4513, 1400, 8000, (.0008, .005)) * .9
    tick = mix(s, *[(wood(.1, 1050 + 24 * i, 4520 + i, .010), t, .3 + .035 * i) for i, t in enumerate(np.cumsum([.0, .34, .30, .26, .22, .18, .14, .11, .09, .07, .06, .05, .05]))])
    return (hiss + crackle) * up + tick


@sound('item.bakufu_burst', ja='爆符が爆ぜる', en='Paper bomb explodes', var=3, vol=1, dist=72)
def _(k):
    s = 1.9
    t = T(s)
    crack = noise(s, 4540 + k) * hit(s, .0004, .012) * 1.2 + smack(s, 4541 + k, 600, 6000, .016, 4)
    body = tvf(noise(s, 4543 + k, .8), None, 300 + 4600 * np.exp(-t / .13) + 700 * np.exp(-t / .5)) * hit(s, .002, .22, .025) * 2.6
    boom = sine(glide(s, 150, 44, .09)) * hit(s, .002, .22, .03) * 1.0 + thump(s, 380, 170, .04, .07, 3) * .6
    rubble = grains(s, env(s, (0, 0), (.12, 150), (.9, 50), (s, 4)), 4546 + k, 320, 3000, (.002, .016)) * .5
    shreds = mix(s, (paper(.9, 4549 + k, 160, 6000), .30, .22))
    return reverb(drive(squash(crack + body + boom, .75) * 1.3, 2.4) + rubble + shreds, 1.1, .15, hi=3600)


@sound('item.kemuri_burst', ja='煙玉が弾ける', en='Smoke bomb bursts', var=2, vol=.95, dist=32)
def _(k):
    s = 1.6
    pop = thump(s, 240, 96, .03, .06) + smack(s, 4560 + k, 380, 3200, .014)
    puff = tvf(noise(s, 4562 + k, .8), 160, env(s, (0, 3800), (.3, 1500), (s, 420))) * env(s, (0, 0), (.02, 1), (.25, .6), (s, 0)) * 1.1
    return pop + puff + mix(s, (grains(.4, 120, 4565 + k, 1200, 5000, (.001, .006)), .0, .5))


@sound('item.hikari_burst', ja='閃光玉が炸裂する', en='Flash bomb bursts', vol=1, dist=48)
def _(k):
    s = 1.8
    t = T(s)
    crack = smack(s, 4570, 1200, 12000, .010, 4) * 1.2 + thump(s, 320, 140, .02, .04)
    mag = bp(noise(s, 4572), 4500, 13000) * hit(s, .002, .16) * .8
    ring = bell(3136, s, 4574, .6) * .28 * env(s, (0, 0), (.05, 1), (s, 1))
    return reverb(crack + mag + ring + grains(s, env(s, (0, 300), (.7, 30), (s, 0)), 4576, 3500, 12000, (.0008, .004)) * .5, .8, .16)


# ---------------------------------------------------------------- 縄と糸
@sound('item.grapple_throw', ja='鉤縄が飛ぶ', en='Grapple thrown', var=2, vol=.85, dist=22)
def _(k):
    s = .6
    t = T(s)
    rope = bp(noise(s, 4600 + k, .3), 500, 3400) * (np.sin(2 * np.pi * (19 * t - 6 * t * t)) ** 2) * env(s, (0, 0), (.08, 1), (s, 0))
    return whoosh(s, 4602 + k, 300, 2100, .2, .6, .3) * .8 + rope * .9 + mix(s, (steel(.3, 1500, 4605 + k, .06), .0, .4))


@sound('item.grapple_bite', ja='鉤が食い込む', en='Hook bites', var=2, vol=.95, dist=36)
def _(k):
    s = .5
    creak = tvf(noise(s, 4612 + k), 300, 900, res=16) * wobble(s, 46, .95, 4613 + k) ** 2 * env(s, (0, 0), (.1, 1), (s, 0))
    return wood(s, 260, 4610 + k, .04) + steel(s, 1300 + 90 * k, 4615 + k, .09) * .8 + smack(s, 4617 + k, 600, 4800, .008) * .8 + creak * .5


@sound('item.grapple_return', ja='縄を手繰る', en='Rope reeled in', vol=.7, dist=18)
def _(k):
    s = .6
    return bp(noise(s, 4620, .2), 600, 3800) * (np.sin(2 * np.pi * 11 * T(s)) ** 2) * env(s, (0, .3), (.2, 1), (s, 0)) * 1.2 + mix(s, (steel(.3, 1500, 4622, .05), .42, .5))


@sound('item.kousen_tie', ja='鋼糸を結ぶ', en='Wire tied', var=2, vol=.65, dist=12)
def _(k):
    s = .5
    x = T(s)
    slide = tvf(noise(s, 4630 + k), 3000 + 2500 * x / s, 7000 + 3500 * x / s, res=10) * swell(s, .5, 1.5, 2) * .6
    return slide + mix(s, (steel(.3, 3600 + 200 * k, 4633 + k, .05), .28, .7), (wood(.2, 700, 4636 + k, .012), .28, .5))


@sound('item.kousen_twang', ja='鋼糸が鳴る', en='Wire twangs', var=2, vol=.9, dist=32)
def _(k):
    s = 1.1
    return reverb(pluck(311 + 24 * k, s, .9965, .95, .06, 4640 + k, .35) * .9 + steel(s, 2480, 4643 + k, .18) * .3, .5, .14)


@sound('item.kousen_cut', ja='鋼糸が食い込む', en='Wire cuts in', var=2, vol=.95, dist=24)
def _(k):
    s = .4
    return smack(s, 4650 + k, 900, 7000, .010) + bp(noise(s, 4652 + k), 2600, 9000) * hit(s, .001, .06) * 1.1 + bp(noise(s, 4654 + k, .4), 400, 1700) * hit(s, .001, .04) * 1.2 + thump(s, 230, 120, .015, .022) * .22


@sound('item.kousen_snap', ja='鋼糸が切れる', en='Wire snaps', vol=.9, dist=32)
def _(k):
    s = .8
    x = T(s)
    whip = tvf(noise(s, 4660), 1500 + 3500 * np.exp(-x * 9), 6000 + 5000 * np.exp(-x * 9), res=9) * hit(s, .001, .10)
    return smack(s, 4662, 1500, 11000, .005, 4) + whip * .8 + sine(glide(s, 1900, 320, .05)) * hit(s, .0005, .07) * .5 + mix(s, (steel(.4, 3300, 4665, .05), .18, .3))


# ---------------------------------------------------------------- 巻物
@sound('item.scroll_open', ja='巻物がひもとかれる', en='Scroll unfurls', vol=.9, dist=16)
def _(k):
    s = .85
    return reverb(mix(s, (cloth(.22, 4700, 700, 5000), 0, .8), (unroll(.6, 4702), .14, 1), (wood(.3, 430, 4705, .045), .66, .9)), .5, .10)


@sound('item.scroll_close', ja='巻物を巻き戻す', en='Scroll rolled back up', vol=.75, dist=12)
def _(k):
    s = .5
    return mix(s, (unroll(.4, 4712)[::-1], 0, .8), (wood(.2, 380, 4715, .04), .34, 1))


@sound('item.scroll_letter', ja='印の字が灯る', en='A sign lights up', var=3, vol=.7, dist=14)
def _(k):
    s = .8
    f = [587.3, 659.3, 784][k % 3]
    brush = bp(noise(s, 4720 + k), 1200, 5200) * env(s, (0, 0), (.02, 1), (.15, .4), (.24, 0), (s, 0)) * wobble(s, 40, .6, 4723) * .55
    return reverb(brush + mix(s, (koto(f, .7, 4726 + k, .5), .05, .55), (bell(f * 4, .6, 4729 + k, .14), .06, .14)), .7, .18)


@sound('item.scroll_burn', ja='紋が身に焼き付く', en='Crest sears into the body', vol=1, dist=28)
def _(k):
    # 0秒=紙が燃え上がる → 字が巡って昂ぶる → 0.6秒=紋が胸へ打ち込まれる（ScrollFx.SLAM と同じ時刻）
    s, hit = 2.6, .6
    catch = tvf(noise(s, 4738), 900, env(s, (0, 1200), (.12, 6500), (hit, 9500), (hit + .05, 2000), (s, 1200))) * env(s, (0, 0), (.03, .8), (.2, .35), (hit - .04, .9), (hit, .1), (hit + .12, 0), (s, 0)) * .5
    rise = mix(s, *[(koto(f, .7, 4730 + i, .5), .06 + .09 * i, .22 + .05 * i) for i, f in enumerate([293.7, 349.2, 440, 523.3, 587.3])])
    b = 1.9
    drum = thump(b, 128, 62, .06, .22, 2.6) + smack(b, 4740, 260, 1500, .02) * .8 + wood(b, 210, 4741, .05) * .6
    sear = tvf(noise(b, 4743), 1400, env(b, (0, 9000), (.8, 3200), (b, 1600))) * env(b, (0, 0), (.02, 1), (.4, .4), (b, 0)) * .55
    emb = grains(b, env(b, (0, 260), (.6, 70), (b, 0)), 4746, 1400, 7500, (.0008, .005)) * .6
    return reverb(catch + rise + mix(s, (drum + sear + emb, hit, 1), (bell(880, 1.7, 4748, .7), hit + .02, .34), (koto(293.7, 1.4, 4749), hit, .45)), 1.2, .2)


@sound('item.scroll_join', ja='切れ端が一つになる', en='Fragments become whole', vol=.9, dist=20)
def _(k):
    s = 1.2
    return reverb(mix(s, (paper(.4, 4760, 380), 0, .9), (smack(.2, 4762, 400, 2600, .012), .16, .8), (thump(.4, 150, 76, .03, .08), .16, .7), (koto(392, 1, 4764), .18, .5), (koto(587.3, 1, 4765), .27, .5)), .9, .18)


@sound('item.scroll_refuse', ja='巻物が開かない', en='Scroll stays shut', vol=.7, dist=10)
def _(k):
    s = .36
    return mix(s, (cloth(.12, 4770, 500, 3000), 0, .7), (wood(.2, 250, 4772, .03), .06, 1), (wood(.2, 222, 4773, .035), .15, .9))


@sound('item.kannou_soak', ja='感応紙に気が滲む', en='Paper drinks the chakra', vol=.8, dist=14)
def _(k):
    s = 2.2
    e = env(s, (0, 0), (.4, .5), (1.8, 1), (s, 0))
    hum = sine(146.8 + 1.4 * np.sin(2 * np.pi * 4.6 * T(s)), s) * .28 + sine(293.7, s) * .2 + sine(440, s) * .12
    return reverb(hum * e + paper(s, 4780, 90, 4200) * .35 + mix(s, *[(drop(.3, 700 + 90 * i, 1500 + 120 * i, 0, .03), .3 + .28 * i, .22) for i in range(6)]), .9, .2)


@sound('item.kannou_done', ja='系統が定まる', en='Affinity awakens', vol=1, dist=28)
def _(k):
    s = 2.6
    return reverb(thump(s, 120, 58, .06, .26, 2.6) + smack(s, 4790, 260, 1500, .02) * .6 + mix(s, *[(koto(f, 2, 4792 + i), .06 + .09 * i, .5) for i, f in enumerate([293.7, 440, 587.3, 880])], (bell(1760, 2, 4799, .8), .36, .22)), 1.5, .22)


@sound('item.coin', ja='銭が鳴る', en='Coins jingle', var=3, vol=.75, dist=10)
def _(k):
    s = .5
    r = rng(4800 + k)
    return mix(s, *[(metal(.4, r.uniform(2300, 3400), 4801 + 9 * k + i, .07, 1.2, 5), .045 * i + r.uniform(0, .015), .7 * .86 ** i) for i in range(5)])


# ---------------------------------------------------------------- 薬と札
@sound('item.ki_up', ja='気が満ちる', en='Chakra wells up', vol=.8, dist=14)
def _(k):
    s = 1.1
    x = T(s)
    rise = tvf(noise(s, 4820, .4), 200 + 900 * x / s, 700 + 2600 * x / s, res=9) * swell(s, .55, 1.6, 2) * 1.1
    return reverb(rise + mix(s, (thump(.4, 130, 72, .05, .1), .02, .6), (koto(440, .9, 4823), .30, .3), (koto(659.3, .8, 4824), .40, .3)), .7, .16)


@sound('item.salve', ja='軟膏を塗る', en='Salve applied', vol=.7, dist=10)
def _(k):
    s = .9
    rub = tvf(noise(s, 4830, .5), 300, 2200, res=6) * (np.sin(2 * np.pi * 2.6 * T(s)) ** 2) * env(s, (0, .3), (.2, 1), (s, 0))
    return rub * 1.1 + mix(s, (wood(.2, 760, 4832, .02), 0, .7), (drop(.3, 380, 620, 0, .04), .2, .25), (drop(.3, 420, 700, 0, .04), .55, .2))


@sound('item.smelling', ja='鼻を突く薬を嗅ぐ', en='Sharp salts inhaled', vol=.75, dist=10)
def _(k):
    s = .9
    x = T(s)
    sniff = tvf(noise(s, 4840), 900 + 900 * x, 3600 + 2600 * x, res=5) * env(s, (0, 0), (.08, .7), (.2, .15), (.28, 1), (.5, 0), (s, 0))
    return sniff + mix(s, (bell(2349, .5, 4842, .16), .46, .22), (wood(.1, 900, 4843, .01), 0, .6))


@sound('item.bandage', ja='包帯を巻く', en='Bandage wound', vol=.75, dist=10)
def _(k):
    s = 1.0
    x = T(s)
    return bp(noise(s, 4850, .2), 600, 4600) * (np.sin(2 * np.pi * 2.4 * x) ** 2) * wobble(s, 50, .7, 4851) * env(s, (0, .5), (.8, 1), (s, 0)) * 1.3 + mix(s, (smack(.2, 4853, 500, 2800, .012), .80, .7))


@sound('item.migawari', ja='身代わり札が裂ける', en='Substitute tag tears', vol=.95, dist=28)
def _(k):
    s = .9
    x = T(s)
    tear = tvf(noise(s, 4860), 900 + 2600 * x, 7500) * wobble(s, 90, .9, 4861) ** 2 * env(s, (0, 0), (.02, 1), (.26, .8), (.3, 0), (s, 0)) * 1.5
    return reverb(tear + mix(s, (wood(.4, 330, 4864, .05), 0, 1), (bell(1175, .7, 4865, .3), .26, .3)), .6, .15)
