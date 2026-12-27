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


# ================================================================ 鼠算・千人分身
def ki(s=1.0, f=1480, tau=.10):
    """拍子木: 樫の角材がかち合う、硬く澄んだ「チョン」"""
    return (sine(f, s) * hit(s, .0006, tau) + sine(f * 1.62, s) * hit(s, .0005, tau * .55) * .6 + sine(f * 2.74, s) * hit(s, .0004, tau * .3) * .4
            + sine(f * .5, s) * hit(s, .001, .035) * .5 + bp(noise(s, 9201), 1800, 8000) * hit(s, .0003, .005) * .9)


def dama(seed, f=1150, tau=.022):
    """算盤の玉がひとつ弾かれる「カチ」"""
    s = .16
    return sine(f, s) * hit(s, .0004, tau) + sine(f * 2.31, s) * hit(s, .0004, tau * .5) * .5 + sine(f * .47, s) * hit(s, .0008, tau * 1.3) * .5 + bp(noise(s, seed), 2200, 7600) * hit(s, .0003, .004) * .7


@sound('ninpo.nezumizan.gasshou', ja='合掌', en='Palms meet', vol=.9)
def _(k):
    s = .8
    x = mix(s, (smack(.2, 9211, 500, 3600, .012), 0, 1), (kane(1), 0, .22), (whoosh(.4, 9212, 300, 1500, .3, .3, .3), .04, .3))
    return reverb(drive(x, 1.3), .9, .20)


@sound('ninpo.nezumizan.hyoushigi', ja='拍子木、倍になる', en='Clappers strike: twice as many', dist=40)
def _(k):
    s = 1.3
    x = mix(s, (ki(), 0, 1.0), (ki(.6, 1510, .05), .028, .28), (whoosh(.3, 9221, 500, 2600, .4, .25, .5), .01, .45), (paper(.3, 9222, 120, 4200), .03, .22))
    return reverb(drive(x, 1.3), 1.1, .22)


@sound('ninpo.nezumizan.tama', ja='算盤の玉が鳴る', en='Abacus beads click', var=3, dist=24)
def _(k):
    s = .4
    x = mix(s, (dama(9231 + k, 1080 + 90 * k), 0, 1), (dama(9234 + k, 1240 + 60 * k, .014), .034, .55))
    return reverb(x, .3, .10)


@sound('ninpo.nezumizan.irekae', ja='するりと入れ替わる', en='Selves trade places', vol=.9)
def _(k):
    s = .7
    x = mix(s, (whoosh(.26, 9241, 500, 3000, .5, .2, .7), 0, .9), (whoosh(.26, 9242, 2600, 600, .5, .3, .7), .07, .6), (ki(.3, 1720, .03), .02, .5))
    return reverb(drive(x, 1.3), .5, .15)


@sound('ninpo.nezumizan.kakare', ja='総勢、駆けだす', en='The whole crowd charges', dist=48)
def _(k):
    s = 2.6
    rng = np.random.default_rng(9251)
    parts = [(odaiko(0), 0, 1.0), (whoosh(.5, 9252, 200, 1900, .4, .25, .6), 0, .7), (moku(1.9, 9253, .9), .05, .30)]
    # 三十一人ぶんの足音が、寄せて、ばらけて、消える
    for i in range(54):
        at = .04 + 1.9 * (i / 54) ** .9 + rng.uniform(-.015, .015)
        parts.append((thump(.12, 150 + rng.uniform(-30, 60), 70, .012, .022), at, .42 * np.sin(np.pi * min(1, .12 + i / 56)) + .08))
    return reverb(drive(mix(s, *parts), 1.7), .8, .16)


@sound('ninpo.nezumizan.koro', ja='玉がころがる', en='A bead bounces', var=2, vol=.7, dist=16)
def _(k):
    s = .4
    return reverb(mix(s, (dama(9261 + k, 820 + 120 * k, .03), 0, 1), (dama(9263 + k, 900 + 120 * k, .02), .11, .35), (dama(9265 + k, 960 + 120 * k, .015), .18, .15)), .3, .10)


@sound('ninpo.nezumizan.gohasan', ja='ご破算', en='The tally is wiped clean', dist=64)
def _(k):
    s = 3.0
    rng = np.random.default_rng(9271)
    parts = [(odaiko(1), 0, 1.0), (thump(.7, 130, 38, .03, .22), 0, 1.0), (wood(.5, 210, 9272, .07), .0, .9), (wood(.4, 340, 9273, .05), .03, .6), (smack(.3, 9274, 400, 3800, .02), 0, .7), (ki(1.0, 1380, .12), .0, .5)]
    # 玉が一度に床へこぼれ、跳ね、転がって静まる
    for i in range(70):
        at = .06 + 1.5 * rng.random() ** 1.9
        parts.append((dama(9280 + i, rng.uniform(760, 1500), rng.uniform(.012, .03)), at, .42 * (1 - at / 1.8) + .04))
    return reverb(drive(mix(s, *parts), 1.7), 1.2, .18)
