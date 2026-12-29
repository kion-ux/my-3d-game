"""忍法・微塵隠れ。素材は「黒色火薬の乾いた破裂」と「紙と木っ端が降る音」と、締めの柝"""
from doton import rumble
from dsp import *
from nksound import sound
from parts import *


def hiuti(s, seed, rate=150):
    """導火線の「しゅうう」"""
    return hp(noise(s, seed), 3200) * (.35 + .65 * wobble(s, 34, .9, seed + 1)) * .5 + grains(s, rate, seed + 2, 2600, 9000, (.001, .005)) * .9


@sound('ninpo.mijin.hi', ja='火薬玉が足もとへ落ちる', en='A powder ball drops', dist=28)
def _(k):
    s = .75
    return mix(s, (hiuti(.46, 15001) * env(.46, (0, .4), (.4, 1), (.46, .2)), 0, .8), (wood(.16, 330, 15004, .04), .30, .8), (thump(.18, 230, 120, .02, .05), .30, .6), (wood(.12, 380, 15005, .03), .39, .4))


@sound('ninpo.mijin.don', ja='姿ごと、木っ端微塵', en='Blown to smithereens, body and all', dist=96)
def _(k):
    s = 3.0
    r = np.random.default_rng(15010)
    y = mix(s, (smack(.18, 15011, 300, 7000, .016, 4.2), 0, 1.25), (thump(.9, 240, 58, .035, .20, 3.2), 0, 1.35), (drive(tvf(noise(.8, 15012, .7), 90, 2600, slope=12) * np.exp(-T(.8) / .13), 2.4), .002, 1.0), (rumble(1.4, 15013, 45, 300) * np.exp(-T(1.4) / .45), .05, .8))
    # 砕けた木が跳ぶ
    p = [(y, 0, 1)]
    for i in range(20):
        t = .03 + .42 * r.random() ** 1.4
        p.append((wood(.12, r.uniform(420, 1500), 15020 + i, r.uniform(.015, .04)), t, r.uniform(.18, .45)))
    # 宙で止まる間（0.25〜0.65秒）は静かで、そのあと降ってくる
    p.append((paper(1.7, 15040, 95, 4200) * env(1.7, (0, 0), (.15, .8), (.6, 1), (1.7, 0)), .68, .55))
    for i in range(26):
        t = .85 + 1.3 * r.random() ** .8
        p.append((wood(.09, r.uniform(700, 2200), 15050 + i, r.uniform(.008, .022)), t, r.uniform(.06, .22)))
    return reverb(mix(s, *p), 1.6, .20)


@sound('ninpo.mijin.deru', ja='もう後ろに立っている', en='Already standing behind them', dist=40)
def _(k):
    s = .8
    return reverb(mix(s, (whoosh(.26, 15071, 500, 3400, .7, .6, .5), 0, .85), (paper(.22, 15072, 240, 3600) * env(.22, (0, .2), (.18, 1), (.22, 0)), .02, .5), (thump(.24, 200, 90, .02, .06, 2), .20, .8), (smack(.08, 15073, 500, 2600, .01, 2), .20, .35)), .8, .16)


@sound('ninpo.mijin.huda', ja='「残念」の札がひらりと落ちる', en='A single slip flutters down: "Too bad"', dist=36)
def _(k):
    s = 2.6
    p = [(paper(.16, 15080 + i, 200, 2600) * np.sin(np.pi * np.linspace(0, 1, len(T(.16)))), .10 + .33 * i, .42 - .04 * i) for i in range(5)]
    p += [(smack(.06, 15090, 900, 3200, .006, 1.6), 1.72, .22), (wood(.5, 1180, 15091, .055), 1.95, .95), (wood(.4, 2360, 15092, .03), 1.95, .30)]
    return reverb(mix(s, *p), 1.2, .22)
