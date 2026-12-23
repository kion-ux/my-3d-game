"""雷遁"""
from dsp import *
from nksound import sound


def tear(s, seed, dens=900, tau=.05, hi=11000):
    """空気が裂ける: 密な不規則の衝撃列"""
    d = grains(s, dens * np.exp(-T(s) / tau) + 14 * np.exp(-T(s) / (tau * 5)), seed, 1400, hi, (.0003, .003), (.4, 1))
    return d + hp(noise(s, seed + 1), 1500) * hit(s, .0002, tau * .4) * wobble(s, 120, .95, seed + 2) * 1.6


def thunder(s, seed, size=1.0):
    t = T(s)
    r = rng(seed)
    crackle = tear(s, seed, 1400, .055) * 1.25
    body = tvf(noise(s, seed + 3, .8), None, 300 + 6800 * np.exp(-t / .07) + 1100 * np.exp(-t / .4)) * hit(s, .001, .20 * size, .02) * 2.4
    sub = sine(glide(s, 96, 27, .16)) * hit(s, .003, .42 * size, .04) * 1.5
    roll = np.zeros(len(t))
    for i in range(9):  # 遠くへ転がっていく雷鳴
        at = r.uniform(.12, s * .72)
        L = r.uniform(.5, 1.3)
        roll += mix(s, (lp(noise(L, seed + 20 + i, 1.7), r.uniform(90, 260)) * swell(L, r.uniform(.15, .4), 1.2, 1.6) * 4.6, at, r.uniform(.35, 1) * np.exp(-at / (s * .42))))
    return reverb(drive(squash(crackle + body + sub, .8) * 1.35 + roll, 2.2), 2.6, .20, hi=2600)


@sound('raiton.spark', ja='雷が散る', en='Lightning sparks', var=4)
def _(k):
    s = .28
    return tear(s, 1200 + 10 * k, 700, .035) + drive(saw(118 + 9 * k, s) * wobble(s, 60, 1, 1205 + k), 4) * hit(s, .001, .05) * .35


@sound('raiton.bolt', ja='稲妻が走る', en='Lightning strikes', var=3, dist=48)
def _(k):
    return thunder(1.9, 1240 + 40 * k, .6)


@sound('raiton.tenrai_kannari.swing', ja='雷を掲げた手を振り下ろす', en='Hand swings down the lightning', dist=32)
def _(k):
    s = .7
    from parts import whoosh
    return drive(whoosh(s, 1380, 380, 3400, .45, .9, .5) + tear(s, 1390, 260, .3) * .4 * swell(s, .5), 1.4)


@sound('raiton.tenrai_kannari.strike', ja='天雷が落ちる', en='Heavenly thunder crashes down', dist=128, dens=3.4)
def _(k):
    s = 5.2
    # 天が裂ける一撃: 裂け目の高い音、胸を打つ胴、大太鼓の皮、遠くへ転がる尾
    split = bp(noise(.5, 1480, .2), 900, 9000) * hit(.5, .0004, .040) * 2.2
    body = drive(sine(glide(1.4, 165, 46, .10)) * hit(1.4, .0008, .34) * 2.2 + bp(noise(1.4, 1481, .8), 140, 1500) * hit(1.4, .001, .16) * 2.0, 2.2)
    skin = modes(1.8, 58 * np.array([1, 1.59, 2.14, 2.65, 3.16, 4.1]), [.60, .34, .22, .15, .10, .06], [1, .7, .5, .35, .25, .15], 1482, bend=.4, bend_tau=.05)
    return mix(s, (thunder(s, 1400, 1.5), 0, 1), (split, 0, 1), (body, .004, 1), (skin, .004, 1.3), (thunder(1.6, 1470, .7), .16, .5), (thunder(2.2, 1475, .9), .62, .35))


@sound('raiton.tenrai_kannari.drum', ja='雷神の太鼓', en="Thunder god's drum", var=3, dist=48)
def _(k):
    s = 1.3
    f = [66, 70, 75][k]
    skin = modes(s, f * np.array([1, 1.59, 2.14, 2.65, 3.16]), [.42, .22, .15, .10, .07], [1, .55, .38, .25, .16], k, bend=.35, bend_tau=.045)
    return reverb(drive(skin * 1.5 + bp(noise(s, 1500 + k, .4), 250, 2600) * hit(s, .0006, .016) * 1.2 + tear(s, 1510 + 9 * k, 500, .06) * .45, 1.8), 1.0, .18)
