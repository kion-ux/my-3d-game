"""鳴り物と社の道具: 太鼓・鐘・鈴緒・賽銭"""
import band
from dsp import *
from nksound import sound
from parts import *


@sound('block.taiko', ja='太鼓が鳴る', en='Taiko drum booms', var=3, dist=32)
def _(k):
    s = .8
    slap = bp(noise(s, 7101 + k, .3), 260, 1500) * hit(s, .0008, .045) * 1.6 + modes(s, (240 + 12 * k) * np.array([1, 1.5, 2.2, 3.1]), [.13, .10, .07, .04], [1, .8, .6, .4], 7105 + k) * .9
    return reverb(mix(s, (hp(band.chudo(k), 130), 0, .55), (slap, 0, 1.3)), .7, .16)


@sound('block.taiko_rim', ja='太鼓の縁を打つ', en='Drum rim clacks', var=2, vol=.8, dist=20)
def _(k):
    s = .3
    return mix(s, (band.rim(k), 0, 1), (wood(.22, 620 + 40 * k, 7100 + k, .03), .001, .5))


@sound('block.oodaiko', ja='大太鼓が轟く', en='Great drum thunders', var=3, dist=48)
def _(k):
    s = 2.4
    x = mix(s, (band.odaiko(k), 0, 1), (bp(noise(.5, 7120 + k, .4), 220, 1200) * hit(.5, .001, .09), .003, .8))
    return reverb(carry(x, .5), 1.6, .24, 140, 3600)[:n(3.0)]


def tsurigane(s, f, seed, tau, beat=.0035):
    """釣鐘: 当たりの「ゴ」、長い胴鳴り、低い送りの唸り。小さなスピーカーでも残るよう 300〜1200Hz の倍音を厚く"""
    q = np.array([.5, 1, 1.19, 1.56, 2.0, 2.52, 3.02, 4.1, 5.3, 6.6])
    a = np.array([.40, .85, .85, .70, .95, .62, .52, .34, .20, .10])
    t = tau * np.array([1.25, 1, .72, .5, .55, .34, .26, .16, .10, .07])
    fr, ta, am = [], [], []
    for i, r in enumerate(q):
        for d in (1 - beat * .5, 1 + beat * (.5 + .1 * i)):
            fr.append(f * r * d)
            ta.append(t[i])
            am.append(a[i] * .6)
    x = modes(s, fr, ta, am, seed)
    knock = bp(noise(s, seed + 5, .5), 180, 1500) * hit(s, .001, .035) * 1.3 + bp(noise(s, seed + 6), 1400, 4200) * hit(s, .0006, .010) * .4
    return x + knock


@sound('block.bonshou', ja='梵鐘が遠くまで響く', en='Temple bell tolls far', var=2, dist=16, q=4)
def _(k):
    s = 9.0
    x = tsurigane(s, 148 - 3 * k, 7140 + k, 2.6)
    return fade(reverb(drive(x, 1.4), 3.0, .22, 120, 3200)[:n(s)], .0005, 1.6)


@sound('block.hanshou', ja='半鐘が打たれる', en='Fire bell clangs', var=3, dist=16)
def _(k):
    s = 2.6
    x = tsurigane(s, 512 + 9 * k, 7160 + k, .62, .0045) + metal(s, 1180, 7170 + k, .25, .8, 6) * .28
    return fade(reverb(x, .9, .14)[:n(s)], .0004, .5)


@sound('block.suzuo', ja='鈴緒の鈴が鳴る', en='Shrine bell rattles', var=3, dist=24)
def _(k):
    s = 1.5
    r = np.random.default_rng(7180 + k)
    y = np.zeros(n(s))
    for i, at in enumerate((0, .13, .29, .42, .60, .82)):                 # 中の玉が転がって打つ「ガラン、ガラン」
        f = 640 * r.uniform(.96, 1.05)
        g = modes(.6, f * np.array([1, 1.02, 1.63, 2.4, 3.3, 4.9]), np.array([.11, .10, .08, .05, .035, .02]), [1, .8, .75, .55, .4, .22], 7181 + i)
        y = y + mix(s, (g + bp(noise(.6, 7190 + i + k * 7), 1200, 5200) * hit(.6, .0004, .006) * .7, at + r.uniform(-.01, .01) * (i > 0), .95 * .80 ** i))
    return reverb(y, .5, .10)[:n(s)]


@sound('block.saisen', ja='賽銭が落ちる', en='Coin drops into the offering box', var=3, vol=.8, dist=16)
def _(k):
    s = 1.1
    p = [(metal(.4, 2600 + 160 * k + 90 * i, 7200 + k * 9 + i, .06, .9, 6), at, a) for i, (at, a) in enumerate(((0, .8), (.10, .55), (.17, .42), (.27, .30)))]
    w = [(wood(.2, 380 + 60 * i, 7230 + k * 5 + i, .03), at, a) for i, (at, a) in enumerate(((.002, .7), (.12, .5), (.33, .55)))]
    return mix(s, *p, *w)


@sound('block.misu', ja='御簾が巻き上がる', en='Reed blind rolls', var=3, vol=.7, dist=16)
def _(k):
    s = .75
    r = np.random.default_rng(7250 + k)
    at = np.cumsum(r.uniform(.022, .046, 16))
    p = [(wood(.09, r.uniform(850, 1500), 7260 + k * 20 + i, .012), a, .55 * np.sin(np.pi * (i + 1) / 17) ** .5) for i, a in enumerate(at)]
    return mix(s, *p, (bp(noise(s, 7259 + k, .3), 900, 3800) * np.sin(np.pi * np.linspace(0, 1, n(s))) ** 1.5, 0, .16))
