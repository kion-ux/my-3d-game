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
