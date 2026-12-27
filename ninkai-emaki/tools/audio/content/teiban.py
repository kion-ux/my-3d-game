"""忍者物の定番の型20術（忍法・口寄せ・体術・封癒・瞳術）の音"""
from band import chudo, kane, odaiko, rim, shime, suzu
from dsp import *
from nksound import sound
from parts import *


def tsuzumi(k=0, f=310, s=.9):
    """小鼓の「ぽん」: 皮がゆるんで高さがすっと下がり、胴が短く鳴る"""
    t = T(s)
    f0 = f * (1 + .34 * np.exp(-t / .035))
    x = sine(f0, s) * hit(s, .001, .11) + sine(f0 * 1.59, s) * hit(s, .001, .05) * .42 + sine(f0 * 2.31, s) * hit(s, .001, .028) * .25
    return x + bp(noise(s, 20 + k), 700, 3200) * hit(s, .001, .012) * .8 + sine(f * .52, s) * hit(s, .003, .16) * .4


def moku(s, seed, tau=.16):
    """やわらかい煙が噴き出す「もふ」"""
    return tvf(noise(s, seed, .7), 160, 420 + 3000 * np.exp(-T(s) / .06)) * hit(s, .006, tau)


# ================================================================ 変化・狸の葉
@sound('ninpo.henge.happa', ja='柿の葉をつまむ', en='A persimmon leaf is plucked', vol=.7)
def _(k):
    s = .5
    return reverb(mix(s, (paper(.24, 9101, 120, 4200) * .7, .0, 1), (wood(.1, 1250, 9102, .012), .02, .35), (whoosh(.3, 9103, 700, 2600, .4, .1, .5), .12, .4)), .4, .12)


@sound('ninpo.henge.petari', ja='葉を額にはる', en='The leaf is slapped on the brow', vol=.8)
def _(k):
    s = .36
    x = smack(s, 9111, 600, 3600, .010) * .9 + drop(s, 420, 900, .012, .03) * .5 + sine(glide(s, 420, 250, .03)) * hit(s, .001, .035) * .6
    return reverb(drive(x, 1.4), .25, .10)


@sound('ninpo.henge.pon', ja='ぽんと化ける', en='Pon! A new shape', var=3, dist=32)
def _(k):
    s = 1.2
    x = mix(s, (tsuzumi(k, 300 + 22 * k), 0, 1.0), (moku(.8, 9121 + k, .20), .004, .75), (smack(.2, 9124 + k, 500, 4200, .012), 0, .45), (paper(.5, 9127 + k, 90, 3800), .10, .16))
    return reverb(drive(x, 1.5), .7, .16)


@sound('ninpo.henge.toku', ja='化けの皮がはがれる', en='The disguise drops', var=2, dist=28)
def _(k):
    s = 1.3
    x = mix(s, (moku(.7, 9131 + k, .16), 0, .8), (tsuzumi(k, 235), .01, .75), (whoosh(.4, 9133 + k, 400, 2200, .3, .3, .4), .05, .5), (paper(.7, 9135 + k, 60, 3600), .28, .2))
    return reverb(drive(x, 1.4), .7, .16)


@sound('ninpo.henge.bareta', ja='尾を見とがめられる', en='The tail is noticed', vol=.85)
def _(k):
    s = 1.0
    x = mix(s, (rim(0), 0, .8), (rim(1), .11, .9), (sine(glide(.35, 620, 1180, .05)) * hit(.35, .004, .09), .10, .4), (pluck(740, .6, .992, .8, .1, 9141, .5), .11, .5))
    return reverb(drive(x, 1.3), .5, .14)


@sound('ninpo.henge.fuiuchi', ja='葉陰からの不意打ち', en='Ambush from under the leaf', var=2, dist=30)
def _(k):
    s = 1.0
    x = mix(s, (whoosh(.24, 9151 + k, 900, 5200, .5, .2, .7), 0, .8), (thump(.4, 190, 60, .03, .08), .03, 1.0), (smack(.3, 9153 + k, 600, 4600, .013), .03, .8), (tsuzumi(k, 420), .05, .7), (paper(.5, 9155 + k, 110, 4600), .08, .28))
    return reverb(drive(x, 1.6), .5, .15)
