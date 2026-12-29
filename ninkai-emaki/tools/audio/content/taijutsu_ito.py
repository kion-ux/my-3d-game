"""体術・糸車。素材は「木の車の軋みと軸受けのことこと」と「張った絹糸の唸り」。染まるほど、唸りが太くなる"""
from dsp import *
from nksound import sound
from parts import *


def unari(s, f, seed, k=1.0):
    """張った糸の唸り。何十本も少しずつずれた高さで鳴る"""
    r = np.random.default_rng(seed)
    x = T(s)
    y = np.zeros(len(x))
    for i in range(9):
        q = f * r.uniform(.985, 1.018) * (1, 1, 1, 2, 2, 3, 1.5, 3, 4)[i]
        y += np.sin(2 * np.pi * q * x + r.uniform(0, 6.28)) * (1, .9, .8, .5, .45, .28, .35, .2, .12)[i]
    return drive(y * .22 * k, 1.6)


def kisimi(s, seed, f=300):
    """木の車の軋み"""
    x = T(s)
    q = np.interp(x, (0, s * .5, s), (f, f * 1.32, f * .94)) * (1 + .03 * wobble(s, 30, 1, seed))
    y = np.sin(2 * np.pi * np.cumsum(q) / SR)
    return np.sign(y) * np.abs(y) ** .4 * (.4 + .6 * wobble(s, 55, 1, seed + 1)) * .35


@sound('taijutsu.itoguruma.haru', ja='気の糸が糸車に張られる', en='Threads of ki string a spinning wheel', dist=48)
def _(k):
    s = 1.3
    p = [(whoosh(.5, 17001, 300, 2400, .55), 0, .8), (kisimi(.34, 17002) * env(.34, (0, 0), (.1, 1), (.34, 0)), .02, .5), (unari(.8, 196, 17003) * env(.8, (0, 0), (.25, 1), (.8, 0)), .12, .55)]
    for i in range(10):     # 十本の糸が順に掛かる
        p.append((pluck(392 * 2 ** ((0, 2, 5, 7, 9, 12, 14, 17, 19, 21)[i] / 12), .5, .990, .7, .1, 17010 + i), .03 + .022 * i, .24))
    return reverb(mix(s, *p), .9, .18)


@sound('taijutsu.itoguruma.mawaru', ja='糸車が回る', en='The wheel whirls', dist=40, var=2)
def _(k):
    s = .62
    p = [(whoosh(.40, 17031 + k, 260, 1500, .5, .7, .3), 0, .85), (unari(.5, 147, 17033 + k) * env(.5, (0, 0), (.16, 1), (.5, 0)), 0, .42), (kisimi(.20, 17035 + k, 260 + 40 * k) * env(.20, (0, 0), (.08, 1), (.20, 0)), .10, .28)]
    for t in (.0, .15):
        p.append((wood(.09, 420 + 60 * k, 17037 + k + int(t * 100), .02), t + .02, .55))
    return mix(s, *p)


@sound('taijutsu.itoguruma.somaru', ja='糸が藍に染まる', en='The threads take a deeper dye', dist=40)
def _(k):
    s = 1.1
    p = [(drop(.3, 700, 300, 0, .08, 17041), 0, .55), (bp(noise(.4, 17042), 500, 2200) * env(.4, (0, 0), (.06, .8), (.4, 0)), 0, .35), (koto(392, .9, 17043, .55), .02, .6), (koto(587.3, .9, 17044, .55), .06, .45), (unari(.7, 220, 17045) * env(.7, (0, 0), (.1, 1), (.7, 0)), .0, .4)]
    return reverb(mix(s, *p), 1.1, .22)


@sound('taijutsu.itoguruma.hajiku', ja='糸に触れて弾かれる', en='Flicked aside by the threads', dist=48, var=3)
def _(k):
    s = .7
    f = (523.3, 587.3, 698.5)[k]
    return reverb(mix(s, (pluck(f, .5, .986, .9, .08, 17051 + k), 0, .8), (pluck(f * 1.5, .4, .984, .9, .08, 17054 + k), .008, .4), (smack(.10, 17057 + k, 700, 4400, .010, 2.6), 0, .85), (whoosh(.26, 17060 + k, 900, 4200, .2, .4, .6), .01, .55), (thump(.18, 240, 130, .015, .045), 0, .5)), .7, .14)


@sound('taijutsu.itoguruma.hodoku', ja='糸が一気にほどけ、鞭の輪になる', en='The threads fly loose as a ring of whips', dist=72)
def _(k):
    s = 1.8
    p = [(kisimi(.16, 17071, 380) * env(.16, (0, .2), (.14, 1), (.16, 0)), 0, .4), (unari(.16, 294, 17072) * env(.16, (0, .2), (.15, 1), (.16, 0)), 0, .55), (whoosh(.62, 17073, 420, 4600, .28, .8, .6), .10, 1.15), (thump(.5, 210, 66, .03, .12, 2.6), .15, 1.1), (smack(.18, 17074, 400, 5200, .014, 3.6), .15, .95)]
    r = np.random.default_rng(17075)
    for i in range(12):     # 鞭の先が次々に鳴る
        t = .17 + .20 * i / 12 + r.uniform(0, .012)
        p.append((smack(.06, 17080 + i, 1600, 8200, .004, 3.0), t, .42 - .02 * i))
        p.append((pluck(392 * r.uniform(1, 3), .4, .982, .9, .08, 17100 + i), t, .14))
    return reverb(mix(s, *p), 1.2, .20)
