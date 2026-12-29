"""瞳術・胡蝶の夢。素材は「薄い翅の羽ばたき（紙より軽い、柔らかい粒）」と「遠い琴」。目が覚めきらない音にする"""
from dsp import *
from nksound import sound
from parts import *

# 都節。夢の側はいつも同じ五音で鳴る
OTO = (587.3, 622.3, 784.0, 880.0, 932.3, 1174.7, 1244.5, 1568.0)


def hane(s, seed, n0, n1, lo=1500, hi=6200, tau=.011):
    """群れの羽ばたき。一粒ずつは「ふ」という柔らかい空気。n0→n1 一秒の粒数"""
    r = np.random.default_rng(seed)
    y = np.zeros(int((s + .2) * SR))
    t = 0.0
    while t < s:
        d = tau * r.uniform(.7, 1.9)
        x = T(d * 5)
        f = lo * (hi / lo) ** r.uniform(.0, .8)
        g = bp(noise(d * 5, int(r.integers(1 << 30))), f * .7, f * 1.7) * np.sin(np.pi * np.minimum(1, x / (d * 5))) ** 1.6
        i = int(t * SR)
        y[i:i + len(g)] += g * r.uniform(.25, 1.0)
        t += r.exponential(1 / (n0 + (n1 - n0) * t / s))
    return y[:len(T(s))]


def ibuki(s, seed, f0, f1, wid=1.5):
    """群れが動かす風"""
    a = bp(noise(s, seed), f0, f0 * wid * 2)
    b = bp(noise(s, seed + 1), f1, f1 * wid * 2)
    u = np.linspace(0, 1, len(T(s)))
    return a * (1 - u) + b * u


@sound('doujutsu.kochou.yubi', ja='指先に蝶がとまる', en='A butterfly settles on a fingertip', dist=32)
def _(k):
    s = 1.5
    p = [(hane(.42, 13001, 26, 10, 2200, 6000), 0, .55), (koto(OTO[5], 1.2, 1, .5), .24, .55), (koto(OTO[6], 1.1, 2, .5), .36, .34), (bell(OTO[7], 1.1, 3, .5), .24, .16)]
    return reverb(mix(s, *p), 1.8, .34)


@sound('doujutsu.kochou.hodokeru', ja='体が蝶へほどける', en='A body comes apart into butterflies', dist=56)
def _(k):
    s = 1.9
    r = np.random.default_rng(13010)
    p = [(hane(s, 13011, 30, 420) * env(s, (0, .2), (.7, 1), (1.3, .7), (s, 0)), 0, .85), (ibuki(s, 13012, 320, 1100) * swell(s, .55, 2.0, 1.6), 0, .55), (thump(.5, 120, 62, .05, .12, 1.6), .16, .35)]
    # 下から上へ、ほどける琴
    for i in range(12):
        p.append((koto(OTO[i % 8] * (1 if i < 8 else 2) * .5, 1.1, 20 + i, .45), .05 + .075 * i + r.uniform(0, .012), .20 + .012 * i))
    return reverb(mix(s, *p), 1.7, .30)


@sound('doujutsu.kochou.mau', ja='蝶の川が流れる', en='A river of butterflies streams past', dist=48, loop=True, vol=.9)
def _(k):
    s = 4.0
    y = hane(s, 13021, 330, 330) * (.8 + .2 * wobble(s, 3.0, 1, 13022)) * .8 + ibuki(s, 13023, 520, 520, 1.6) * (.45 + .3 * wobble(s, 1.3, 1, 13024))
    return loop(y, .4)


@sound('doujutsu.kochou.nemuru', ja='敵が眠りに落ちる', en='A foe drifts off to sleep', dist=40, var=3)
def _(k):
    s = 1.8
    a = (OTO[3], OTO[2], OTO[0]) if k == 0 else (OTO[4], OTO[3], OTO[1]) if k == 1 else (OTO[5], OTO[3], OTO[2])
    p = [(hane(.55, 13031 + k, 240, 20) * env(.55, (0, 1), (.55, 0)), 0, .7), (whoosh(.5, 13035 + k, 260, 1500, .3, .4, .5), 0, .32)]
    for i, f in enumerate(a):
        p.append((koto(f * .5, 1.4, 40 + i + k, .4), .05 + .16 * i + .03 * i * i, .5 - .08 * i))
    # 深い寝息をひとつ
    p.append((bp(noise(.9, 13038 + k), 260, 900) * env(.9, (0, 0), (.45, 1), (.9, 0), curve=1.4), .7, .22))
    return reverb(mix(s, *p), 1.7, .32)


@sound('doujutsu.kochou.modoru', ja='蝶が集まり、人の姿に戻る', en='The butterflies gather back into a person', dist=56)
def _(k):
    s = 2.3
    p = [(hane(1.1, 13041, 420, 60) * env(1.1, (0, .5), (.35, 1), (1.1, 0)), 0, .85), (ibuki(.9, 13042, 1100, 300) * swell(.9, .6, 1.8, 2.0), 0, .55), (thump(.55, 150, 70, .05, .14, 1.8), .66, .55), (paper(.3, 13043, 120, 2600), .64, .22)]
    for i in range(9):
        p.append((koto(OTO[7 - i % 8] * .5, 1.0, 60 + i, .45), .02 + .07 * i, .17))
    p += [(koto(OTO[0] * .5, 1.6, 75, .55), .68, .55), (koto(OTO[3] * .5, 1.6, 76, .55), .70, .40), (bell(OTO[5], 1.4, 77, .7), .70, .14)]
    return reverb(mix(s, *p), 1.8, .30)
