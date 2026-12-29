"""忍法・縮地・標。素材は「屏風の扇が続けて当たる音（紙を張った木の枠）」と「拍子木」と「鈴」"""
from doton import rumble
from dsp import *
from nksound import sound
from parts import *


def ougi(seed, f=310, big=1.0):
    """扇が一枚、隣へ当たる「ぱた」。木枠の胴と、張った紙の空気"""
    r = np.random.default_rng(seed)
    s = .22
    y = mix(s, (wood(.16, f * r.uniform(.94, 1.06), seed, .030), 0, .55), (smack(.10, seed + 1, 700, 3600, .010, 2.2), 0, .50), (thump(.20, 210 * r.uniform(.9, 1.1), 110, .02, .045, 1.8), 0, .60 * big), (paper(.12, seed + 2, 260, 3000), .004, .16))
    return y


def patapata(s, n, t0, t1, seed, f0, f1, v0=.55, v1=1.0, kasoku=1.35):
    r = np.random.default_rng(seed)
    p = []
    for i in range(n):
        u = i / (n - 1)
        p.append((ougi(seed + 10 * i, f0 + (f1 - f0) * u), t0 + (t1 - t0) * (1 - (1 - u) ** (1 / kasoku) if kasoku > 1 else u ** kasoku) + r.uniform(0, .006), v0 + (v1 - v0) * u))
    return p


def rin(s, f, seed, tau=.5):
    """小さな鈴。玉が当たるたびに鳴る"""
    r = np.random.default_rng(seed)
    y = np.zeros(int((s + .5) * SR))
    t = 0.0
    k = 0
    while t < s * .72:
        g = bell(f * r.uniform(.995, 1.005), .42, seed + k, tau * .32) * (1 if k % 2 == 0 else .55) * (1 - t / s) ** .7
        i = int(t * SR)
        y[i:i + len(g)] += g[:len(y) - i]
        t += r.uniform(.052, .085)
        k += 1
    return y[:len(T(s))]


@sound('ninpo.shukuchi.tatu', ja='石の道しるべが立つ', en='A stone waymark rises', dist=48)
def _(k):
    s = 1.5
    return reverb(mix(s, (rumble(.5, 14001, 60, 240), 0, .7), (grains(.55, 260, 14002, 500, 3800, (.003, .014)) * env(.55, (0, .3), (.2, 1), (.55, 0)), 0, .55), (thump(.5, 170, 68, .03, .12, 2.2), .22, 1.0), (smack(.12, 14003, 400, 2400, .014, 2.6), .22, .5), (rin(.8, 2650, 14004), .30, .22)), 1.1, .20)


@sound('ninpo.shukuchi.suzu', ja='標の鈴が鳴る。敵が近い', en='A waymark bell jingles: a foe is near', dist=40)
def _(k):
    s = 1.3
    return reverb(mix(s, (rin(.62, 2650, 14010), 0, .8), (rin(.55, 2650, 14011), .52, .62)), 1.3, .22)


@sound('ninpo.shukuchi.tatamu', ja='道が屏風のように畳まれる', en='The road folds up like a screen', dist=64)
def _(k):
    s = 1.5
    p = patapata(s, 12, .10, .62, 14020, 250, 420, kasoku=1.0)
    p += [(whoosh(.75, 14021, 240, 1500, .72, .7, .3), 0, .55), (rumble(.7, 14022, 50, 170), 0, .40), (ougi(14023, 190, 1.6), .70, 1.0), (thump(.35, 150, 62, .03, .10, 2.2), .70, .85), (koto(392.0, 1.0, 5, .5), .70, .22), (koto(587.3, 1.0, 6, .5), .73, .18)]
    return reverb(mix(s, *p), 1.1, .18)


@sound('ninpo.shukuchi.matagu', ja='ひと足でまたぐ', en='One stride across', dist=48)
def _(k):
    s = 1.1
    return reverb(mix(s, (whoosh(.34, 14031, 300, 2100, .55, .6, .4), 0, .9), (thump(.30, 190, 80, .02, .07, 2.2), .24, .9), (smack(.10, 14032, 600, 3000, .012, 2.2), .24, .45), (wood(.4, 980, 14033, .07), .24, .32)), 1.0, .18)


@sound('ninpo.shukuchi.hiraku', ja='背後で道がもとの長さへ開く', en='The road unfolds behind', dist=64)
def _(k):
    s = 1.8
    p = patapata(s, 12, .04, .74, 14040, 420, 230, .95, .45, 1.0)
    p += [(whoosh(.9, 14041, 1500, 260, .25, .7, .3), 0, .55), (rumble(.8, 14042, 45, 160), .05, .35)]
    for i, f in enumerate((587.3, 523.3, 440.0, 392.0, 293.7)):
        p.append((koto(f, 1.0, 14043 + i, .5), .10 + .11 * i, .24))
    return reverb(mix(s, *p), 1.2, .20)
