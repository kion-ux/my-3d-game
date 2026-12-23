"""画面と知らせ"""
from dsp import *
from nksound import sound
from parts import *


@sound('ui.select', ja='選ぶ', en='Select', vol=.5)
def _(k):
    s = .12
    return wood(s, 1180, 2500, .016) * .8 + paper(s, 2501, 60) * .15


@sound('ui.click', ja='押す', en='Click', vol=.6)
def _(k):
    s = .22
    return reverb(wood(s, 860, 2510, .030), .3, .10)


@sound('ui.tab', ja='頁をめくる', en='Page turns', var=2, vol=.7)
def _(k):
    s = .34
    return paper(s, 2520 + 5 * k, 260) + mix(s, (paper(.12, 2523 + k, 400, 7000), .20, .7))


@sound('ui.open', ja='絵巻を開く', en='Scroll unrolls', vol=.8)
def _(k):
    s = .75
    roll = paper(s, 2540, 320, 6000) * env(s, (0, .4), (.3, 1), (s, .2))
    return reverb(roll + mix(s, (wood(.4, 640, 2545, .05), .0, .55), (wood(.4, 560, 2546, .06), .44, .7)), .5, .12)


@sound('ui.close', ja='絵巻を閉じる', en='Scroll rolls shut', vol=.75)
def _(k):
    s = .5
    return reverb(paper(s, 2560, 300, 5200) * env(s, (0, 1), (.3, .6), (s, 0)) * .8 + mix(s, (wood(.3, 520, 2565, .055), .26, .9)), .4, .12)


@sound('ui.stamp', ja='印を捺す', en='Seal stamped', vol=.95)
def _(k):
    s = .5
    return reverb(drive(thump(s, 170, 64, .02, .05) + wood(s, 330, 2580, .04) * .5 + smack(s, 2581, 300, 2200, .012) * .5, 1.7) + mix(s, (paper(.2, 2585, 200), .05, .35)), .35, .10)


@sound('ui.deny', ja='できない', en='Denied', vol=.7)
def _(k):
    s = .34
    return mix(s, (wood(.2, 300, 2600, .03), 0, 1), (wood(.2, 268, 2601, .035), .10, 1))


@sound('ui.notice', ja='知らせ', en='Notice', vol=.6)
def _(k):
    s = 1.3
    return reverb(koto(587.3, s, 2610) * .8 + mix(s, (koto(880, 1.2, 2611), .11, .8)), 1.0, .2)


@sound('ui.ready', ja='術が満ちる', en='Technique ready', vol=.45)
def _(k):
    s = .9
    return reverb(bell(1760, s, 2620, .30) * .6 + mix(s, (bell(2637, .8, 2621, .22), .05, .3)), .7, .18)


# 都節の音階（レ・ミ♭・ソ・ラ・シ♭）で駆け上がり、最後に和音と鈴
@sound('ui.level_up', ja='位が上がる', en='Rank rises', vol=.9)
def _(k):
    s = 3.4
    f = [293.7, 311.1, 392.0, 440.0, 466.2, 587.3, 622.3, 784.0]
    p = [(koto(v, 2.2, 2630 + i), .075 * i, .62 + .04 * i) for i, v in enumerate(f)]
    p += [(koto(v, 2.6, 2650 + i), .68 + .018 * i, .8) for i, v in enumerate((293.7, 440, 587.3, 880, 1174.7))]
    drum = modes(1.4, 62 * np.array([1, 1.59, 2.14, 2.65]), [.45, .22, .14, .1], [1, .5, .35, .2], 3, bend=.4, bend_tau=.05)
    return reverb(mix(s, *p, (drive(drum * 1.4, 1.8), .68, .95), (bell(1174.7, 2.4, 2660, 1.0), .70, .28)), 1.8, .24)


@sound('ui.area', ja='土地に入る', en='New area', vol=.8)
def _(k):
    s = 4.2
    drum = modes(1.8, 55 * np.array([1, 1.59, 2.14, 2.65]), [.6, .28, .17, .1], [1, .5, .3, .18], 5, bend=.3, bend_tau=.06)
    f = [(koto(v, 3.2, 2680 + i), .55 + .16 * i, .62) for i, v in enumerate((220.0, 293.7, 311.1, 440.0))]
    return reverb(mix(s, (drive(drum * 1.4, 1.7), 0, 1), (drive(drum, 1.7), .34, .45), *f), 2.4, .30)
