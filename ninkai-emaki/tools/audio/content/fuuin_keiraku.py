"""封印・経絡断ち・灯消し。素材は「ふっ、と吹き消す息」と「芯のくすぶり」と「小さな鈴（灯の音）」。灯が減るほど、鈴が減っていく"""
from dsp import *
from nksound import sound
from parts import *

#: 灯の五つの音（陰音階）。額・右肩・左肩・胸・腹
NE = (1174.7, 880.0, 932.3, 698.5, 587.3)


def iki(s, seed, f=1500):
    """唇を細めて吹く、短い息の「ふっ」。低い所に息の当たりがひとつ"""
    a = tvf(noise(s, seed), np.interp(T(s), (0, s * .2, s), (f * .7, f, f * .28)), .9) * env(s, (0, 0), (.012, 1), (s * .35, .45), (s, 0))
    b = lp(noise(s, seed + 1), 240) * env(s, (0, 0), (.008, 1), (.07, .1), (s, 0)) * 1.8
    return a + b


def shin(s, seed):
    """消えた芯が、ちりちりと縮む"""
    r = np.random.default_rng(seed)
    y = np.zeros(len(T(s)))
    for _ in range(int(s * 26)):
        i = int(r.uniform(0, 1) ** 1.8 * (len(y) - 400))
        n = int(r.uniform(60, 220))
        y[i:i + n] += r.standard_normal(n) * np.exp(-np.arange(n) / (n * .22)) * r.uniform(.2, 1)
    return bp(y, 2600, 9000) * env(s, (0, 1), (s, 0))


@sound('fuuin.keiraku.kamae', ja='体の中の灯が、ひとつずつ見えてくる', en='Five lamps glow into sight', dist=32)
def _(k):
    s = 2.2
    n = [(bell(NE[4 - i], 1.3, 17001 + i, .30), .16 + .085 * i, .34) for i in range(5)]
    return reverb(mix(s, (lp(noise(.9, 17010), 420) * env(.9, (0, 0), (.4, 1), (.9, 0)), 0, .8), (thump(.5, 92, 58, .05, .18, 1.2), .02, .7), (paper(.18, 17012, 300, 2600), .05, .30), *n), 1.6, .30)


@sound('fuuin.keiraku.tuku', ja='二本の指がまっすぐ走る', en='Two fingers dart forward', dist=24, var=3)
def _(k):
    s = .42
    return reverb(mix(s, (whoosh(.20, 17020 + k, 700, 4200, .30, .45, .5), 0, .8), (smack(.05, 17024 + k, 900, 5200, .006, 1.6), .015, .35)), .4, .08)


@sound('fuuin.keiraku.kesu', ja='灯がふっと消える', en='A lamp is snuffed out', dist=48, var=3)
def _(k):
    s = 1.3
    x = T(.5)
    kie = np.sin(2 * np.pi * np.cumsum(np.interp(x, (0, .08, .5), (980, 900, 520))) / SR) * np.exp(-x / .09)
    return reverb(mix(s, (smack(.09, 17030 + k, 600, 3800, .010, 2.6), 0, .95), (thump(.24, 176, 84, .012, .07, 1.6), .004, .85), (iki(.30, 17034 + 2 * k, 1500 + 160 * k), .035, 1.0), (kie, .02, .30), (shin(.9, 17042 + k), .22, .34)), .9, .20)


@sound('fuuin.keiraku.tatu', ja='紐がぎゅっと締まり、術の出口が結ばれる', en='A cord cinches shut', dist=64)
def _(k):
    s = 1.5
    r = T(.22)
    kisimi = bp(noise(.22, 17051), 700, 3200) * (.5 + .5 * np.sin(2 * np.pi * np.cumsum(np.interp(r, (0, .22), (46, 120))) / SR)) * env(.22, (0, .1), (.17, 1), (.22, 0))
    return reverb(mix(s, (whoosh(.26, 17050, 300, 2200, .6, .7, .5), 0, .6), (kisimi, .04, .9), (wood(.34, 340, 17052, .07), .25, 1.0), (thump(.5, 120, 62, .02, .16, 1.9), .25, 1.0), (bell(466.2, 1.0, 17054, .18), .27, .30)), 1.1, .22)


@sound('fuuin.keiraku.owari', ja='五つめが消え、体から力が落ちる', en='The last light goes out', dist=80)
def _(k):
    s = 2.8
    n = [(bell(NE[i] * .5, 1.1, 17060 + i, .22), .02 + .055 * i, .28 - .03 * i) for i in range(5)]
    f = [(iki(.26, 17066 + 2 * i, 1400 - 170 * i), .03 + .055 * i, .55) for i in range(5)]
    x = T(1.2)
    otiru = np.sin(2 * np.pi * np.cumsum(np.interp(x, (0, .45, 1.2), (150, 52, 40))) / SR) * env(1.2, (0, 0), (.06, .7), (.46, 1), (1.2, 0))
    return reverb(mix(s, *n, *f, (otiru, .10, .9), (thump(.9, 96, 40, .03, .30, 2.4), .52, 1.1), (paper(.26, 17080, 120, 1500), .54, .5), (shin(1.4, 17082), .75, .26)), 2.0, .30)


@sound('fuuin.keiraku.tomosu', ja='灯がぽっとともる', en='A lamp is lit again', dist=40)
def _(k):
    s = 1.9
    po = bp(noise(.34, 17091), 240, 1800) * env(.34, (0, 0), (.025, 1), (.10, .4), (.34, 0))
    return reverb(mix(s, (shin(.10, 17090)[::-1], 0, .5), (po, .06, 1.0), (thump(.3, 150, 110, .02, .10, 1.0), .06, .55), (bell(1174.7, 1.5, 17092, .34), .08, .42), (bell(1760.0, 1.2, 17093, .22), .15, .20), (koto(587.3, 1.4, 17094, .5), .07, .32)), 1.4, .28)
