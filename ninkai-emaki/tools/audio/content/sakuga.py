"""作画（カットイン・場面転換・大題字・止め絵）の音"""
from dsp import *
from band import odaiko, shime
from nksound import sound
from parts import *  # noqa


@sound('sakuga.obi', ja='気迫が走る', en='A surge of resolve', dist=16)
def _(k):
    s = .85
    x = mix(s, (whoosh(.34, 9100, 500, 5200, .55, .4, .8, 1.6, 2.6), 0, 1.1), (metal(.7, 1240, 9104, .22, 1.2), .13, .34), (thump(.4, 190, 82, .05, .10), .12, .9))
    return reverb(drive(x, 1.5), .8, .18)


@sound('sakuga.kaigan', ja='目を見開く', en='Eyes snap open', dist=16)
def _(k):
    s = 1.55
    t = T(s)
    rise = tvf(noise(s, 9110, .6), 200 + 900 * (t / s) ** 2, 900 + 4200 * (t / s) ** 2, res=5) * env(s, (0, 0), (.24, .12), (1.05, .9), (1.12, 0), (s, 0), curve=1.4)
    x = mix(s, (rise, 0, .55), (bell(1960, .9, 9112, .5), .02, .30), (metal(1.1, 830, 9113, .4, 1.3), .25, .42), (smack(.2, 9114, 900, 5200, .02), .25, .8), (thump(.6, 150, 62, .06, .16), .26, 1.1),
            (whoosh(.3, 9116, 700, 5600, .8, .5, .8, 2.2, 1.2), .86, .9))
    return reverb(drive(x, 1.5), 1.1, .22)


@sound('sakuga.daiji', ja='題字が叩きつけられる', en='A brushed title slams down', var=3, dist=16)
def _(k):
    s = .75
    x = mix(s, (odaiko(k)[:n(.7)], 0, 1.0), (smack(.2, 9120 + k, 420, 3600, .018), 0, .9), (paper(.3, 9124 + k, 260), .02, .4), (wood(.2, 620, 9127 + k, .05), 0, .7))
    return carry(drive(x, 1.6), .55)


@sound('sakuga.kiri', ja='一太刀で画が割れる', en='The scene is cut in two', var=2, dist=16)
def _(k):
    s = .75
    x = mix(s, (metal(.65, 1650 + 140 * k, 9130 + k, .20, 1.5), .0, .55), (whoosh(.26, 9132 + k, 1400, 7600, .25, .25, 1.0, 1.0, 2.6), 0, 1.15), (paper(.45, 9134 + k, 240), .10, .45), (thump(.3, 210, 90, .04, .07), .03, .6))
    return drive(x, 1.5)


@sound('sakuga.sumi', ja='墨がにじむ', en='Ink bleeds across', dist=16)
def _(k):
    s = .95
    x = tvf(noise(s, 9140, .9), 180, 1500, res=4) * swell(s, .4, 1.4, 1.6) * 1.2 + grains(s, 90, 9141, 300, 1900, (.004, .02)) * swell(s, .45, 1.2, 1.4) * .6
    return drive(mix(s, (x, 0, 1), (drop(.3, 320, 900, 0, .05), .10, .5), (drop(.3, 260, 700, 0, .06), .34, .4)), 1.4)


@sound('sakuga.yabure', ja='紙が破れる', en='Paper tears apart', dist=16)
def _(k):
    s = .7
    tear = grains(s, 900, 9150, 1100, 7600, (.0006, .003)) * env(s, (0, .3), (.05, 1), (.30, .8), (s, 0), curve=1.3)
    return drive(mix(s, (tear, 0, 1.1), (tvf(noise(s, 9151), 700, 3800, res=3) * hit(s, .003, .16), 0, .9), (thump(.25, 240, 120, .03, .05), 0, .5)), 1.5)


@sound('sakuga.harai', ja='太い筆が走る', en='A broad brush sweeps', dist=16)
def _(k):
    s = .7
    x = tvf(noise(s, 9160, .5), 320 + 1500 * T(s) / s, 1400 + 3400 * T(s) / s, res=5) * swell(s, .35, 1.2, 1.7) * wobble(s, 46, .55, 9161)
    return drive(mix(s, (x, 0, 1.4), (smack(.15, 9162, 300, 1800, .03), 0, .5)), 1.4)


@sound('sakuga.hikari', ja='光に焼かれる', en='Burned to white', dist=16)
def _(k):
    s = .9
    return reverb(drive(mix(s, (tvf(noise(s, 9170), 1200, 8200, res=3) * hit(s, .004, .22), 0, .7), (bell(1480, .8, 9171, .4), 0, .4), (thump(.4, 170, 70, .05, .12), 0, .9)), 1.4), .9, .2)


@sound('sakuga.tome', ja='時が止まる一瞬', en='An instant frozen', dist=16)
def _(k):
    s = .5
    return drive(mix(s, (odaiko(1)[:n(.45)], 0, .6), (smack(.16, 9180, 700, 4600, .012, 4), 0, 1.0), (wood(.2, 980, 9181, .03), 0, .8)), 1.7)
