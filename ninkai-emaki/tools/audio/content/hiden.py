"""秘伝の音。墨染流: 濡れた毛・漆の柄・墨の重い飛沫・紙の上を走る筆・墨から生まれた虎の喉。緋龍流: 槍と絹と火と、天の龍"""
from dsp import *
from nksound import sound
from parts import *
from katon import crackle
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


# ================================================================ 緋龍流: 長い柄のしなり・絹の吹き流しがはためく音・火の帯・天の龍

def kinu(s, seed, rate=15, k=1.0, hi=3000):
    """濡れていない絹が風をはらんで、ばたばたと鳴る"""
    x = T(s)
    f = np.abs(np.sin(np.pi * rate * x + 1.7 * wobble(s, 5, 1, seed))) ** 5
    return tvf(noise(s, seed + 1, .3), 320, 700 + (hi - 700) * f, res=2) * (.15 + f) * k


def hono(s, seed, lo=160, hi=4200, up=.3):
    """炎の帯が空を渡る"""
    e = swell(s, up, 1.3, 1.6)
    return tvf(noise(s, seed, .7), lo, 420 + (hi - 420) * e, res=3) * wobble(s, 21, .45, seed + 1) * e


def koe(s, seed, f, o, r=26, k=3.4):
    """天の龍の声。低い三重の喉に、管を吹くような倍音"""
    t = T(s)
    v = sum(drive(saw(f * m, s, seed + i) * wobble(s, r + 5 * i, .5, seed + 9 + i), k) for i, m in enumerate((1, .5, 1.498)))
    pipe = (sine(f * 4.02) * .4 + sine(f * 5.98) * .26 + sine(f * 3.0) * .3) * wobble(s, 9, .35, seed + 20)
    return tvf(v, 150, o, res=7) + bp(v, 900, 2400) * .32 + tvf(noise(s, seed + 21, .7), 320, o * 2.1, res=3) * .8 * wobble(s, r, .7, seed + 22) + pipe * .7


@sound('hiden.hiryuusou.swing', ja='緋龍槍が唸る', en='Crimson dragon spear hums', var=3, vol=.9)
def _(k):
    s = .55
    return drive(whoosh(s, 9400 + 9 * k, 260, 2300 + 180 * k, .38, 1.0, .35) + mix(s, (kinu(.42, 9403 + k, 17 + k, .9), .10, .75)) + metal(s, 1240 + 50 * k, 9406 + k, .22, .5) * .10 * swell(s, .4), 1.4)


@sound('hiden.hiryuusou.thrust', ja='槍が空を貫く', en='Spear pierces the air', var=2, vol=.9)
def _(k):
    s = .45
    return drive(whoosh(s, 9420 + 9 * k, 420, 3400, .22, .8, .5, 1.4, 2.6) * 1.1 + smack(s, 9423 + k, 500, 2600, .016) * .5 + mix(s, (kinu(.3, 9426 + k, 24, .8), .10, .6)), 1.4)


@sound('hiden.hiryuusou.big', ja='槍が風を巻いて大きく回る', en='Spear heaves round', var=2)
def _(k):
    s = .9
    return drive(whoosh(s, 9440 + 9 * k, 170, 1900, .42, 1.4, .3) * 1.2 + hono(s, 9443 + k, 180, 2600, .4) * .7 + mix(s, (kinu(.7, 9446 + k, 13, 1.0), .16, .8)), 1.5)


@sound('hiden.hiryuusou.spin', ja='吹き流しが輪を描く', en='Streamers trace a ring', var=2, vol=.75)
def _(k):
    s = .5
    return drive(whoosh(s, 9460 + 9 * k, 220, 1500 + 140 * k, .5, .9, .25) * .8 + kinu(s, 9463 + k, 19, .8) * swell(s, .5, 1, 1), 1.3)


@sound('hiden.hiryuusou.set', ja='槍をぴたりと据える', en='Spear snaps to rest', var=2, vol=.8)
def _(k):
    s = .5
    return wood(s, 330 + 16 * k, 9480 + k, .05) * .9 + metal(s, 1560, 9483 + k, .20, .6) * .28 + mix(s, (kinu(.35, 9486 + k, 12, .8), .05, .7))


@sound('hiden.hiryuusou.butt', ja='金の石突が地を打つ', en='Golden butt strikes the ground', var=2)
def _(k):
    s = .8
    return thump(s, 200, 72, .03, .07) * .8 + smack(s, 9500 + k, 320, 2000, .015) + metal(s, 640 + 22 * k, 9503 + k, .5, .7) * .45


@sound('hiden.hiryuusou.hit', ja='緋龍槍が斬り裂く', en='Crimson dragon spear cuts', var=3)
def _(k):
    s = .5
    return drive(smack(s, 9520 + k, 420, 3000, .02) * 1.2 + thump(s, 180 + 10 * k, 70, .03, .06) * .7 + metal(s, 1380 + 70 * k, 9523 + k, .18, .8) * .25 + hono(s, 9526 + k, 300, 3000, .12) * .6, 1.6)


@sound('hiden.hiryuusou.stick', ja='槍が落ちて地に突き立つ', en='Spear falls and sticks in the ground', dist=48)
def _(k):
    s = 1.5
    t = T(s)
    hum = metal(s, 420, 9543, .6, .6) * .4 * (1 + .6 * np.sin(2 * np.pi * 13 * t))
    return reverb(mix(s, (whoosh(.4, 9540, 500, 2600, .8, .7, .5) * .7, 0, 1), (thump(.6, 220, 74, .03, .09) + smack(.6, 9541, 300, 2400, .02) * 1.2, .30, 1), (hum[:n(1.1)], .30, 1), (kinu(.8, 9545, 9, .7), .36, .7)), .8, .15)


@sound('hiden.hirin.open', ja='緋の輪が三重に開く', en='Three crimson rings spread', dist=48)
def _(k):
    s = 1.7
    parts = [(drive(hono(.8, 9560 + 7 * i, 170, 4600 - 500 * i, .14) * 1.6 + thump(.8, 190 - 22 * i, 62, .04, .11) * .9 + smack(.8, 9564 + i, 320, 2600, .02) * .8, 1.6), .0 + .20 * i, 1 - .12 * i) for i in range(3)]
    return reverb(drive(mix(s, *parts) + crackle(s, 9580, np.interp(T(s), [0, .3, s], [60, 80, 4])) * .4, 1.4), .8, .12)


@sound('hiden.tentou_yari.throw', ja='槍を天へ投げ放つ', en='Spear is hurled to heaven', dist=48)
def _(k):
    s = 1.5
    t = T(s)
    up = np.interp(t, [0, .1, 1.1, s], [300, 700, 2600, 3000])
    return reverb(drive(whoosh(s, 9600, 240, 3200, .12, 1.2, .5, 1.3, 2.4) + tvf(noise(s, 9601, .4), up * .7, up * 1.5, res=8) * env(s, (0, 0), (.1, 1), (.7, .5), (s, 0)) * .9 + mix(s, (kinu(.9, 9603, 21, .8), .08, .7)), 1.5), 1.0, .18)


@sound('hiden.tentou_yari.fall', ja='緋の星が落ちて来る', en='A crimson star comes down', dist=64)
def _(k):
    s = .75
    t = T(s)
    f = np.interp(t, [0, s], [3000, 700])
    return drive(tvf(noise(s, 9620, .4), f * .6, f * 1.5, res=8) * (t / s) ** 1.6 * 2 + hono(s, 9621, 200, 3800, .85) * 1.2 + kinu(s, 9623, 26, .6) * (t / s), 1.6)


@sound('hiden.tentou_yari.pillar', ja='火柱が天へ昇る', en='A pillar of fire climbs to heaven', dist=80, dens=2.6)
def _(k):
    s = 2.4
    t = T(s)
    core = thump(s, 230, 58, .05, .22) * 1.3 + smack(s, 9640, 300, 3200, .03) * 1.6 + metal(s, 380, 9641, .7, .6) * .3
    roar = tvf(noise(s, 9642, .8), 170, np.interp(t, [0, .06, .5, 1.3, s], [700, 6000, 3600, 1600, 300]), res=4) * env(s, (0, 0), (.03, 1), (.8, .65), (s, 0), curve=1.4) * wobble(s, 19, .45, 9643) * 2
    lift = tvf(noise(s, 9644, .3), np.interp(t, [0, 1.2, s], [420, 1900, 2200]), np.interp(t, [0, 1.2, s], [800, 3600, 4000]), res=8) * swell(s, .3, 1, 1.8) * .8
    return reverb(drive(core + roar + lift + crackle(s, 9645, np.interp(t, [0, .2, 1.4, s], [30, 100, 40, 5])) * .4, 1.8), 1.2, .15)


# ---------------------------------------------------------------- 奥義・緋龍天昇

@sound('hiden.hiryuu_tenshou.sora', ja='空が緋に染まる', en='The sky turns crimson', dist=96)
def _(k):
    s = 3.0
    t = T(s)
    drums = sum(mix(s, (modes(1.4, np.array([70, 112, 151, 204]) * (1 + .03 * i), [.5, .3, .2, .15], [1, .6, .4, .3], 9660 + i) * hit(1.4, .001, .5) + bp(noise(1.4, 9670 + i), 400, 2000) * hit(1.4, .0006, .02) * 1.2, at, v)) for i, (at, v) in enumerate(((0, .6), (.36, .7), (.62, .85), (.76, 1.15))))
    wind = tvf(noise(s, 9680, .8), 170, 500 + 1900 * swell(s, .35), res=4) * swell(s, .3, 1.2, 1.4) * 1.4
    gong = modes(s, [196, 311, 466, 622, 933], [1.5, 1.2, .9, .6, .4], [.5, .45, .35, .3, .2], 9681) * .5
    return reverb(drive(drums * 1.1 + wind + gong * env(s, (0, 0), (.76, 0), (.78, 1), (s, 0)), 1.5), 1.8, .22)


@sound('hiden.hiryuu_tenshou.wa', ja='天で火の輪が広がる', en='Fire rings widen in the sky', dist=128)
def _(k):
    s = 1.7
    t = T(s)
    beat = np.abs(np.sin(np.pi * np.cumsum(np.interp(t, [0, 1.2, s], [5, 11, 13])) / SR)) ** 3
    ring = tvf(noise(s, 9700, .6), 220, 700 + 3600 * beat, res=5) * (.25 + beat) * np.clip(t / .9, .15, 1)
    rise = saw(110 * 2 ** (1.5 * (t / s) ** 1.6), s, 9701)
    return reverb(drive(ring * 1.7 + tvf(rise, 200, 500 + 1700 * (t / s) ** 2, res=5) * .32 * (t / s) + metal(s, 520, 9702, 1.0, .5) * .2, 1.5) * env(s, (0, 0), (.08, .8), (1.45, 1), (s, 0)), 1.2, .2)


@sound('hiden.hiryuu_tenshou.kumo', ja='雲を割って緋の龍が現れる', en='The crimson dragon splits the clouds', dist=160, dens=2.8)
def _(k):
    s = 3.8
    t = T(s)
    split = thump(s, 210, 56, .07, .30) * 1.2 + tvf(noise(s, 9720, .6), 180, np.interp(t, [0, .08, .6, 1.6, s], [500, 5800, 2600, 1100, 300]), res=3) * env(s, (0, 0), (.03, 1), (.8, .5), (2.2, .2), (s, 0), curve=1.4) * 1.8
    f = np.interp(t, [0, .5, .95, 1.5, 2.4, s], [92, 104, 168, 150, 96, 70])
    o = np.interp(t, [0, .5, 1.0, 1.8, s], [420, 520, 1500, 900, 400])
    e = env(s, (0, 0), (.45, 0), (.9, 1), (1.8, .85), (2.9, 0), (s, 0), curve=1.3)
    body = hono(s, 9730, 160, 2600, .55) * 1.0 + kinu(s, 9733, 6, .7, 2200) * swell(s, .5, 1, 1)
    return reverb(drive(split + koe(s, 9740, f, o) * e * 1.2 + body, 1.7), 2.4, .22, hi=4000)


@sound('hiden.hiryuu_tenshou.tama', ja='紅の珠が顎の前に集まる', en='Crimson pearls gather before the jaws', dist=128)
def _(k):
    s = 1.2                                                     # 直後の無音へ渡すので、ぷつりと切る
    t = T(s)
    u = (t / s) ** 2
    tone = saw(98 * 2 ** (2.0 * u), s, 9760) * wobble(s, 30, .4, 9761)
    air = tvf(noise(s, 9762, .5), 220 + 700 * u, 800 + 5600 * u, res=5) * 1.3
    beads = sum(mix(s, (sine(glide(.16, 700 + 90 * (i % 7), 1500 + 110 * (i % 5), .05)) * hit(.16, .004, .05), .06 + 1.05 * (1 - (1 - i / 26) ** 1.7), .18 + .012 * i)) for i in range(26))
    return (drive(tvf(tone, 180, 500 + 2600 * u, res=6) * .55 + air, 1.6) * (.15 + .85 * u) + beads) * env(s, (0, 0), (.05, 1), (s - .02, 1), (s, 0))


@sound('hiden.hiryuu_tenshou.hanatsu', ja='龍が白い珠を放つ', en='The dragon looses the white pearl', dist=160)
def _(k):
    s = 1.0
    t = T(s)
    crack = smack(s, 9780, 500, 4600, .02) * 2 + thump(s, 260, 70, .04, .12) * 1.2
    ray = tvf(noise(s, 9781, .4), np.interp(t, [0, .3, s], [2600, 900, 400]), np.interp(t, [0, .3, s], [6400, 2600, 900]), res=6) * hit(s, .002, .22) * 1.8
    return reverb(drive(crack + ray + sine(glide(s, 880, 196, .10)) * hit(s, .002, .16) * .6, 1.7), 1.2, .2)


@sound('hiden.hiryuu_tenshou.bakuen', ja='緋の爆炎が天地を呑む', en='Crimson blast swallows earth and sky', dist=192, dens=3.4)
def _(k):
    s = 4.2
    t = T(s)
    core = modes(s, [62, 98, 137, 190, 251], [.7, .5, .34, .24, .18], [1, .8, .6, .45, .3], 9800) * hit(s, .001, .6) * 1.5 + smack(s, 9801, 260, 4400, .035) * 2 + bp(noise(s, 9802, .4), 300, 1500) * hit(s, .002, .16) * 1.8 + lp(noise(s, 9806, 1.4), 240) * env(s, (0, 0), (.02, 1), (.9, .5), (2.6, .12), (s, 0), curve=1.3) * 3
    roar = tvf(noise(s, 9803, .8), 160, np.interp(t, [0, .05, .5, 1.6, s], [600, 6800, 3600, 1300, 260]), res=3) * env(s, (0, 0), (.03, 1), (1.0, .6), (2.4, .22), (s, 0), curve=1.4) * wobble(s, 14, .45, 9804) * 2.2
    fall = lp(grains(s, np.interp(t, [0, .5, 1.6, s], [0, 60, 90, 6]), 9805, 320, 2600, (.004, .03)), 1500) * 1.2
    return reverb(drive(core + roar + fall, 1.9), 2.2, .2)


@sound('hiden.hiryuu_tenshou.ren', ja='連なる爆炎', en='Chained blasts', var=2, dist=160, dens=2.8)
def _(k):
    s = 2.0
    t = T(s)
    core = thump(s, 210 - 24 * k, 56, .05, .20) * 1.4 + smack(s, 9820 + k, 280, 3400, .028) * 1.7
    roar = tvf(noise(s, 9823 + k, .8), 160, np.interp(t, [0, .05, .4, 1.1, s], [600, 5600, 2900, 1200, 260]), res=3) * env(s, (0, 0), (.03, 1), (.6, .5), (s, 0), curve=1.4) * wobble(s, 17, .45, 9826 + k) * 2 + lp(noise(s, 9827 + k, 1.4), 260) * hit(s, .01, .45) * 2.4
    return reverb(drive(core + roar + crackle(s, 9829 + k, np.interp(t, [0, .3, s], [30, 90, 4])) * .15, 1.8), 1.6, .18)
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
