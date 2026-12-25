"""秘伝の音。墨染流: 濡れた毛・漆の柄・墨の重い飛沫・紙の上を走る筆・墨から生まれた虎の喉"""
from dsp import *
from nksound import sound
from parts import *
from raiton import beast_voice


def wet(s, seed, tau=.09, lo=260, hi=1900, rate=900):
    """墨の飛沫。大きな塊が開いて、粒がばらばらと落ちる"""
    x = T(s)
    slap = tvf(noise(s, seed, .5), lo, hi * np.exp(-x / (tau * 1.6)) + 420) * hit(s, .001, tau) * 2.4
    body = sine(glide(s, 360, 130, tau * .5)) * hit(s, .001, tau * .8) * .7
    rain = grains(s, rate * np.exp(-x / (tau * 3.2)), seed + 1, 420, 2600, (.004, .022), (.15, 1), 14) * .75
    return lp(slap + body + rain, 2600)


def bristle(s, seed, lo=500, hi=2600, up=.4, k=1.0):
    """毛の束が面を擦る。ざらついた帯に、細かな引っ掛かり"""
    x = T(s)
    e = swell(s, up, 1.2, 1.8)
    rub = tvf(noise(s, seed, .2), lo, lo + (hi - lo) * e) * e * (.72 + .28 * wobble(s, 70, 1, seed + 1))
    return lp(rub * 1.5 * k + grains(s, 700 * e, seed + 2, 700, 3200, (.001, .006), (.1, .7)) * .5 * k, 3600)


@sound('hiden.oofude.dip', ja='穂が墨を吸う', en='Brush soaks up ink', var=2)
def _(k):
    s = .9
    b = mix(s, (drop(.2, 240, 520, .0, .05, 9000 + k), .10, .8), (drop(.2, 300, 640, .0, .04, 9003 + k), .26, .6), (drop(.2, 210, 430, .0, .06, 9006 + k), .43, .55))
    return reverb(wet(s, 9010 + 5 * k, .06, 240, 1300, 380) * .8 + b + bristle(s, 9020 + k, 260, 1100, .5) * .5, .5, .12, hi=2600)


@sound('hiden.oofude.wash', ja='墨が水へ流れ出る', en='Ink washes out into water')
def _(k):
    s = 1.3
    x = T(s)
    return tvf(noise(s, 9040, .6), 220, 900 + 500 * np.sin(x * 9)) * swell(s, .4, 1, 1.6) * 1.6 + grains(s, 60, 9041, 300, 900, (.02, .05), (.3, 1), 30) * swell(s, .5) * 1.2


@sound('hiden.oofude.spin', ja='大筆が頭上で回る', en='Great brush wheels overhead', vol=.85)
def _(k):
    s = .75
    return drive(mix(s, (whoosh(.34, 9060, 260, 1300, .5, 1.0, .25), 0, .8), (whoosh(.32, 9063, 280, 1600, .5, 1.0, .28), .20, .9), (whoosh(.34, 9066, 300, 2000, .5, 1.0, .3), .38, 1.0)), 1.3)


@sound('hiden.oofude.swing', ja='大筆が唸る', en='Great brush sweeps', var=3, vol=.9)
def _(k):
    s = .5
    return drive(whoosh(s, 9080 + 9 * k, 230, 1700 + 160 * k, .40, 1.1, .3) + bristle(s, 9083 + k, 420, 2300, .45) * .55 + mix(s, (wet(.28, 9086 + k, .035, 380, 1700, 420), .19, .35)), 1.4)


@sound('hiden.oofude.big', ja='大筆が風を巻き込む', en='Great brush heaves round', var=2)
def _(k):
    s = .8
    return drive(whoosh(s, 9100 + 9 * k, 180, 1500, .52, 1.4, .3) * 1.2 + bristle(s, 9103 + k, 300, 2100, .55) * .7 + mix(s, (wet(.4, 9106 + k, .05, 300, 1500, 520), .38, .45)), 1.5)


@sound('hiden.oofude.butt', ja='柄の尻が地を突く', en='Shaft butt strikes the ground', var=2)
def _(k):
    s = .5
    return wood(s, 210 + 14 * k, 9120 + k, .06) * 1.3 + thump(s, 190, 70, .03, .06) * .8 + smack(s, 9123 + k, 300, 1800, .014) * .9


@sound('hiden.oofude.hit', ja='濡れた穂が叩きつけられる', en='Wet bristles slam home', var=3, dist=28)
def _(k):
    s = .65
    return reverb(drive(squash(wet(s, 9140 + 7 * k, .07, 260, 2300, 800) + smack(s, 9145 + k, 320, 2500, .020) * 1.6 + thump(s, 210, 80, .03, .08) * .8, .7), 1.6), .4, .12, hi=3000)


@sound('hiden.oofude.slam', ja='墨が王冠のように跳ね上がる', en='Ink leaps up in a crown', dist=40)
def _(k):
    s = 1.3
    return reverb(drive(squash(wet(s, 9170, .15, 200, 2000, 1500) * 1.2 + smack(s, 9175, 260, 2200, .030) * 1.8 + thump(s, 170, 58, .04, .16) * .8 + mix(s, (wet(.7, 9178, .10, 400, 1800, 600), .30, .4)), .7), 1.6), .8, .14, hi=3000)


@sound('hiden.oofude.step', ja='得物の重みごと踏み込む', en='Heavy step under the brush', var=2, vol=.7)
def _(k):
    s = .4
    return thump(s, 165 + 12 * k, 66, .03, .06) + smack(s, 9160 + k, 260, 1500, .016) * 1.1 + bristle(s, 9163 + k, 300, 1300, .2) * .3


# ---------------------------------------------------------------- 墨虎三連

@sound('hiden.sumi_tora.stroke', ja='大筆が宙に弧を引く', en='Great brush draws an arch in the air', dist=40)
def _(k):
    s = 1.0
    x = T(s)
    drag = bristle(s, 9200, 300, 3000, .22, 1.3)
    return reverb(drive(whoosh(s, 9203, 200, 1900, .22, 1.3, .3) * 1.1 + drag + mix(s, (wet(.6, 9206, .08, 280, 1700, 700), .14, .7)) + sine(glide(s, 210, 320, .2)) * swell(s, .25, 1, 2.5) * .12, 1.5), .7, .14, hi=3200)


@sound('hiden.sumi_tora.stripe', ja='縞が一筆ずつ入る', en='Stripes brushed in', var=4, vol=.8, dist=24)
def _(k):
    s = .26
    return bristle(s, 9220 + 7 * k, 520 + 60 * k, 2900 + 200 * k, .30, 1.2) + smack(s, 9223 + k, 500, 2300, .010) * .55 + mix(s, (drop(.1, 420 + 50 * k, 260, 0, .03, 9226 + k), .10, .3))


@sound('hiden.sumi_tora.roar', ja='墨の虎が吼える', en='Ink tiger roars', var=3, dist=56)
def _(k):
    s = 1.25
    x = T(s)
    f = (104, 88, 120)[k]
    o = np.clip(1.25 - np.abs(x - .30) / .42, 0, 1)
    v = beast_voice(s, 9240 + 9 * k, f + 95 * np.exp(-((x - .26) / .17) ** 2) - 24 * np.clip((x - .5) / .6, 0, 1), o, 27 + 3 * k) * env(s, (0, .1), (.07, .6), (.22, 1), (.55, .65), (.95, .1), (s, 0))
    burst = mix(s, (wet(.6, 9247 + k, .09, 260, 2000, 900), 0, .55))
    return reverb(drive(squash(v * 1.25 + burst, .8), 1.5), .9, .14, hi=3000)


@sound('hiden.sumi_tora.run', ja='墨の虎が駆ける', en='Ink tiger bounds along', loop=True, vol=.8, dist=28)
def _(k):
    # 四本脚の襲歩。run は 10tick 周期を 1.55 倍速で回す
    cyc = 10 / 1.55 / 20
    s = cyc * 8
    out = np.zeros(n(s + .4))
    r = rng(9270)
    for c in range(10):
        for i, u in enumerate((.02, .10, .52, .63)):
            at = (c + u) * cyc
            if at > s + .15:
                continue
            q = .20
            paw = sine(glide(q, 260 + 30 * (i % 2), 110, .03)) * hit(q, .001, .028) * .9 + wet(q, 9271 + i + 4 * (c % 3), .022, 360, 1700, 260) * .55 + bp(noise(q, 9290 + i, .3), 420, 1800) * hit(q, .001, .016) * 1.1
            a = n(at)
            m = min(len(paw), len(out) - a)
            out[a:a + m] += paw[:m] * (.8 + .3 * r.random())
    x = T(s + .4)
    breath = bp(noise(s + .4, 9299, .3), 420, 1700) * (.5 + .5 * np.sin(2 * np.pi * x / (cyc * 2))) ** 2 * .22
    return loop(out + breath, .15)[:n(s)]


@sound('hiden.sumi_tora.leap', ja='墨の虎が跳びかかる', en='Ink tiger pounces', var=2, dist=40)
def _(k):
    s = .85
    x = T(s)
    v = beast_voice(s, 9310 + 9 * k, 118 + 14 * k + 110 * np.exp(-((x - .22) / .12) ** 2), np.clip(1.25 - np.abs(x - .24) / .24, 0, 1), 34) * env(s, (0, .2), (.08, .5), (.20, 1), (.42, .55), (.6, 0), (s, 0))
    return drive(squash(v * 1.15 + whoosh(s, 9315 + k, 300, 2100, .30, 1.0, .3) * .8 + mix(s, (wet(.35, 9318 + k, .04, 320, 1600, 500), .10, .5)), .8), 1.4)


@sound('hiden.sumi_tora.bite', ja='墨の牙が食い込む', en='Ink fangs sink in', var=2, dist=36)
def _(k):
    s = .55
    jaw = mix(s, (smack(.35, 9330 + k, 420, 3000, .013), 0, 1.6), (smack(.35, 9333 + k, 300, 1900, .022), .016, 1.2))
    return drive(squash(jaw * 1.3 + sine(glide(s, 400, 140, .05)) * hit(s, .001, .07) * .7 + wet(s, 9336 + k, .04, 300, 1700, 400) * .6 + beast_voice(s, 9339, np.full(n(s), 92.), np.full(n(s), .25)) * hit(s, .02, .15) * .6, .8), 1.6)


@sound('hiden.sumi_tora.burst', ja='虎が墨の飛沫に還る', en='Tiger bursts into ink', var=2, dist=56, dens=3.0)
def _(k):
    s = 1.8
    x = T(s)
    boom = wet(s, 9350 + 9 * k, .17, 190, 2200, 1900) * 1.3 + smack(s, 9354 + k, 260, 2400, .034) * 1.9 + thump(s, 190, 62, .04, .16) * .9
    rain = mix(s, (grains(1.4, 210 * np.exp(-T(1.4) / .45), 9357 + k, 380, 1700, (.006, .03), (.2, 1), 18), .22, .8))
    return reverb(drive(squash(boom + rain, .65), 1.6), 1.0, .15, hi=2800)


@sound('hiden.sumi_tora.fade', ja='墨が地へ染みてゆく', en='Ink seeps into the ground')
def _(k):
    s = 1.1
    return wet(s, 9380, .10, 220, 1200, 500) * .8 + tvf(noise(s, 9382, .7), 200, 800) * swell(s, .3, 1, 1.4) * .9


# ---------------------------------------------------------------- 永字八法・墨染み・墨すべり

@sound('hiden.fude.kaku', ja='濡れた穂が紙を擦る', en='Wet bristles drag across paper', var=4, vol=.85, dist=28)
def _(k):
    # 紙に下ろす → 引く（毛がばらけて掠れる） → 留めて離す
    s = .46
    x = T(s)
    e = env(s, (0, 0), (.03, 1), (.20 + .02 * k, .8), (.30, .25), (s, 0))
    paper = tvf(noise(s, 9400 + 9 * k, .15), 520, 1500 + 1500 * e) * e * (.66 + .34 * wobble(s, 62 + 9 * k, 1, 9401 + k))
    hair = grains(s, 900 * e, 9402 + k, 900, 3300, (.001, .005), (.1, .8)) * .7
    return lp(drive(lp(paper * 1.9 + hair * .6, 2300) + wet(s, 9404 + k, .025, 320, 1500, 300) * .9 + smack(s, 9406 + k, 420, 1800, .010) * .9, 1.4), 2800)


@sound('hiden.fude.tobu', ja='書いた字が飛び立つ', en='The painted character takes flight', dist=48)
def _(k):
    s = 1.1
    inkan = mix(s, (wood(.3, 240, 9420, .03) * 1.2 + smack(.3, 9421, 380, 2100, .012) * 1.2, 0, 1))
    return reverb(drive(squash(inkan * .7 + whoosh(s, 9423, 160, 1700, .20, 1.3, .35) * 1.4 + bristle(s, 9425, 260, 2300, .22) * .9 + thump(s, 150, 58, .04, .14) * .8 + mix(s, (wet(.7, 9428, .10, 260, 1700, 700), .05, .6)), .7), 1.5), .7, .13, hi=3000)


@sound('hiden.sumi.hajike', ja='墨染みが弾ける', en='Ink stain bursts', var=3, dist=36)
def _(k):
    s = .8
    return reverb(drive(squash(wet(s, 9440 + 9 * k, .10, 280, 2300, 1300) * 1.3 + smack(s, 9443 + k, 320, 2600, .016) * 1.7 + thump(s, 230, 80, .03, .08) * .7 + mix(s, (drop(.12, 520 + 60 * k, 240, 0, .04, 9446 + k), .16, .5), (drop(.12, 430, 210, 0, .04, 9449 + k), .27, .4)), .7), 1.5), .5, .12, hi=3200)


@sound('hiden.suberi.loop', ja='大筆が墨を引きながら滑る', en='Great brush skids along, laying ink', loop=True, vol=.8, dist=28)
def _(k):
    s = 1.6
    q = s + .3
    w = .72 + .28 * wobble(q, 38, 1, 9461)
    rub = bp(noise(q, 9460, .3), 380, 1700) * w * 1.1 + grains(q, np.full(n(q), 620.), 9463, 700, 2900, (.001, .006), (.1, .7)) * .5
    gurgle = grains(q, np.full(n(q), 90.), 9466, 260, 900, (.012, .04), (.2, 1), 12) * .7
    return loop(lp(drive(lp(rub, 2200) + gurgle, 1.3), 2600), .2)[:n(s)]


# ---------------------------------------------------------------- 円相・墨龍

@sound('hiden.ensou.stroke', ja='息ひとつで円相を引く', en='A circle in one breath', dist=48)
def _(k):
    s = 1.15
    x = T(s)
    e = env(s, (0, 0), (.06, .8), (.36, 1), (.56, .7), (.72, .15), (s, 0))
    drag = tvf(noise(s, 9500, .15), 320, 900 + 2100 * e) * e * (.7 + .3 * wobble(s, 58, 1, 9501)) * 1.7 + grains(s, 1100 * e, 9502, 700, 3200, (.001, .006), (.1, .8)) * .7
    breath = bp(noise(s, 9504, .4), 500, 1500) * swell(s, .55, 1.2, 2) * .35
    ring = (sine(np.full(n(s), 196.)) + .5 * sine(np.full(n(s), 294.))) * env(s, (0, 0), (.5, .1), (.62, .5), (s, 0)) * .16
    return reverb(drive(drag + whoosh(s, 9506, 190, 1500, .40, 1.5, .3) * .8 + breath + ring + mix(s, (wet(.5, 9508, .06, 280, 1600, 500), .55, .6)), 1.4), .8, .14, hi=3200)


@sound('hiden.ensou.rise', ja='円相から墨の龍が昇る', en='An ink dragon rises from the circle', dist=80, dens=3.0)
def _(k):
    s = 2.4
    x = T(s)
    well = tvf(noise(s, 9520, .6), 130, 300 + 1500 * np.clip(x / .5, 0, 1) * np.exp(-x / 1.1)) * env(s, (0, .2), (.35, 1), (1.1, .6), (s, 0)) * 1.8
    boom = wet(s, 9522, .22, 170, 2100, 1900) * 1.3 + thump(s, 140, 48, .06, .26) * 1.0 + smack(s, 9524, 240, 2000, .036) * 1.6
    rain = mix(s, (grains(2.0, 240 * np.exp(-T(2.0) / .6), 9526, 360, 1700, (.006, .03), (.2, 1), 18), .35, .8))
    return reverb(drive(squash(well + boom + rain, .65), 1.6), 1.2, .16, hi=2800)


@sound('hiden.ensou.roar', ja='墨の龍が吼える', en='Ink dragon roars', var=2, dist=96)
def _(k):
    s = 2.3
    x = T(s)
    o = np.clip(1.3 - np.abs(x - .75) / .9, 0, 1)
    f = 66 + 8 * k + 62 * np.exp(-((x - .55) / .34) ** 2) - 14 * np.clip((x - 1.0) / 1.0, 0, 1)
    a = env(s, (0, .1), (.14, .7), (.45, 1), (1.2, .7), (1.8, .15), (s, 0))
    v = beast_voice(s, 9540 + 9 * k, f, o, 21 + 2 * k) + .6 * beast_voice(s, 9543 + k, f * 1.52, o, 27)
    gurgle = grains(s, 160 * a, 9546 + k, 240, 1000, (.01, .04), (.2, 1), 14) * .8 + bp(noise(s, 9548 + k, .5), 300, 1300) * a * .4
    return reverb(drive(squash((v + gurgle) * a * 1.2, .8), 1.6), 1.3, .17, hi=3000)


@sound('hiden.ensou.swim', ja='墨の龍が空を泳ぐ', en='Ink dragon swims through the air', loop=True, vol=.85, dist=48)
def _(k):
    s = 2.4
    q = s + .4
    x = T(q)
    m = .55 + .45 * np.sin(2 * np.pi * x / 1.2) ** 2
    flow = tvf(noise(q, 9560, .6), 160, 500 + 900 * m) * m * 1.6
    hair = bp(noise(q, 9562, .3), 500, 2200) * m * (.7 + .3 * wobble(q, 44, 1, 9563)) * .55
    drip = grains(q, 70 * m, 9565, 280, 1200, (.01, .035), (.2, 1), 14) * .8
    return loop(lp(drive(flow + hair * .7 + drip, 1.4), 2500), .3)[:n(s)]


@sound('hiden.ensou.coil', ja='墨の龍が巻き締める', en='Ink dragon coils tight', dist=48)
def _(k):
    s = 1.2
    x = T(s)
    e = env(s, (0, .2), (.25, 1), (.8, .7), (s, 0))
    creak = tvf(noise(s, 9580, .3), 240, 900) * e * (.5 + .5 * wobble(s, 22, 1, 9581)) * 1.6
    return reverb(drive(squash(creak + whoosh(s, 9583, 170, 1300, .3, 1.4, .4) + bristle(s, 9585, 260, 1700, .3) + mix(s, (smack(.4, 9587, 280, 1700, .02), .08, 1), (smack(.4, 9588, 260, 1500, .02), .30, .9), (smack(.4, 9589, 240, 1400, .02), .50, .8)), .7), 1.6), .6, .12, hi=2800)


@sound('hiden.ensou.slam', ja='墨の龍が獲物を叩きつける', en='Ink dragon slams its prey down', dist=96, dens=3.0)
def _(k):
    s = 2.4
    boom = wet(s, 9600, .24, 160, 2300, 2300) * 1.4 + smack(s, 9602, 230, 2300, .045) * 2.2 + thump(s, 135, 44, .07, .34) * 1.2
    rain = mix(s, (grains(2.0, 300 * np.exp(-T(2.0) / .55), 9604, 340, 1700, (.006, .034), (.2, 1), 20), .26, .9))
    return reverb(drive(squash(boom + rain, .6), 1.7), 1.2, .16, hi=2800)


# ---------------------------------------------------------------- 墨の雨

@sound('hiden.ame.scoop', ja='墨を天へ撒き上げる', en='Ink flung up at the sky', dist=48)
def _(k):
    s = 1.4
    return reverb(drive(squash(whoosh(s, 9620, 200, 2100, .24, 1.3, .4) * 1.3 + bristle(s, 9622, 320, 2600, .24) + mix(s, (wet(.9, 9624, .12, 280, 2100, 1200), .16, 1), (grains(.9, 160 * np.exp(-T(.9) / .4), 9626, 500, 2100, (.004, .016), (.2, 1), 12), .4, .7)), .7), 1.5), .9, .15, hi=3200)


@sound('hiden.ame.rain', ja='墨の雨が降りしきる', en='Black rain needles down', loop=True, vol=.9, dist=40)
def _(k):
    s = 3.0
    q = s + .5
    w = .8 + .2 * wobble(q, 3, 1, 9640)
    hiss = bp(noise(q, 9641, .35), 700, 2600) * w * .55
    needles = grains(q, np.full(n(q), 260.), 9643, 900, 3000, (.002, .009), (.1, 1)) * .8
    drops = grains(q, np.full(n(q), 55.), 9645, 300, 1100, (.01, .035), (.2, 1), 14) * .9
    return loop(lp(drive(hiss * .8 + needles * .7 + drops, 1.3), 2800), .4)[:n(s)]


@sound('hiden.ame.soak', ja='墨が体に染みる', en='Ink soaks in', var=2, vol=.8, dist=20)
def _(k):
    s = .5
    return wet(s, 9660 + 5 * k, .05, 320, 1500, 500) + mix(s, (drop(.12, 380 + 60 * k, 190, 0, .05, 9663 + k), .10, .6))
