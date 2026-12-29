"""封印・巻物納め。素材は「乾いた和紙の長い音」と「軸木の転がり」と「墨が紙へ吸われる音」"""
from dsp import *
from nksound import sound
from parts import *


def korogari(s, seed, f=520, r0=40, r1=16):
    """軸木が転がる「からら」"""
    r = np.random.default_rng(seed)
    y = np.zeros(int((s + .2) * SR))
    t = 0.0
    while t < s:
        g = wood(.10, f * r.uniform(.9, 1.12), int(r.integers(1 << 30)), .016)
        i = int(t * SR)
        y[i:i + len(g)] += g * r.uniform(.5, 1)
        t += 1 / (r0 + (r1 - r0) * t / s) * r.uniform(.85, 1.15)
    return y[:len(T(s))]


def sumi(s, seed, f0=900, f1=240):
    """墨が吸いこまれる「しゅぽ」"""
    x = T(s)
    a = bp(noise(s, seed), 300, 3200) * env(s, (0, .1), (s * .62, 1), (s * .72, .05), (s, 0))
    b = np.sin(2 * np.pi * np.cumsum(np.interp(x, (0, s * .6, s * .75, s), (f1, f0, f0 * .4, f0 * .3))) / SR) * env(s, (0, 0), (s * .55, .35), (s * .68, 1), (s * .95, 0))
    return a + b * .8


@sound('fuuin.makimono.hiraku', ja='空の巻物を横一文字にひらく', en='A blank scroll snaps open', dist=48)
def _(k):
    s = 1.0
    return reverb(mix(s, (paper(.34, 16001, 420, 4600) * env(.34, (0, .5), (.12, 1), (.34, 0)), 0, .95), (korogari(.22, 16002, 560, 70, 40), .01, .5), (smack(.12, 16003, 700, 4200, .012, 2.4), .19, .85), (thump(.24, 210, 110, .02, .06), .19, .6), (whoosh(.26, 16004, 600, 3000, .6), 0, .4)), .9, .16)


@sound('fuuin.makimono.osameru', ja='術が絵になって紙に納まる', en='A jutsu is drawn into the paper', dist=48, var=3)
def _(k):
    s = 1.1
    f = (392.0, 440.0, 523.3)[k]
    return reverb(mix(s, (sumi(.26, 16010 + k), 0, .9), (smack(.10, 16014 + k, 400, 2600, .012, 2.0), .16, .7), (paper(.30, 16018 + k, 160, 3000) * np.exp(-T(.30) / .09), .17, .55), (koto(f, .9, 16022 + k, .5), .17, .42), (thump(.22, 170, 85, .02, .06), .16, .7)), 1.0, .20)


@sound('fuuin.makimono.maku', ja='くるくると巻き取る', en='Rolling it all up', dist=36)
def _(k):
    s = .9
    return reverb(mix(s, (korogari(.42, 16031, 480, 26, 52), 0, .75), (paper(.44, 16032, 300, 3600) * env(.44, (0, .3), (.36, 1), (.44, 0)), 0, .6), (wood(.2, 420, 16033, .05), .44, .95)), .7, .14)


@sound('fuuin.makimono.musubu', ja='紐をきゅっと結ぶ', en='The cord is pulled tight', dist=28)
def _(k):
    s = .6
    x = T(.16)
    kyu = np.sin(2 * np.pi * np.cumsum(np.interp(x, (0, .16), (620, 980))) / SR) * wobble(.16, 60, .8, 16041) * env(.16, (0, 0), (.1, 1), (.16, 0))
    return reverb(mix(s, (kyu + bp(noise(.16, 16042), 1200, 4000) * env(.16, (0, 0), (.1, .8), (.16, 0)), 0, .6), (wood(.16, 520, 16043, .04), .17, .8), (bell(1760, .4, 16044, .16), .18, .16)), .7, .16)


@sound('fuuin.makimono.nage', ja='巻物を空へ放る', en='The scroll is tossed skyward', dist=56)
def _(k):
    s = 1.4
    return reverb(mix(s, (whoosh(.46, 16051, 350, 2600, .45, .6, .4), .08, .9), (korogari(.24, 16052, 600, 60, 40), .40, .45), (paper(.40, 16053, 420, 4600) * env(.40, (0, .4), (.12, 1), (.40, 0)), .42, .9), (smack(.14, 16054, 600, 4200, .014, 2.6), .60, .95), (thump(.3, 200, 95, .02, .07), .60, .7), (odaiko_(.8, 16055), .60, .5)), 1.2, .20)


def odaiko_(s, seed):
    return thump(s, 150, 74, .03, .16, 1.8)


@sound('fuuin.makimono.okiru', ja='絵が紙から起き上がる', en='A picture rises off the page', dist=64, var=3)
def _(k):
    s = 1.1
    f = (587.3, 659.3, 784.0)[k]
    return reverb(mix(s, (paper(.16, 16061 + k, 260, 3600), 0, .5), (sumi(.20, 16064 + k, 1400, 500)[::-1], .0, .55), (whoosh(.34, 16068 + k, 500, 3600, .25, .5, .5), .06, .85), (smack(.12, 16072 + k, 500, 3600, .012, 2.6), .06, .8), (thump(.26, 230, 100, .02, .07, 2.2), .06, .8), (koto(f, .8, 16076 + k, .6), .06, .40)), 1.0, .18)
