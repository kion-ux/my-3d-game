"""水遁。素材は「泡（上へ滑る短い正弦）」「砕ける飛沫」「うねる水の胴」"""
from dsp import *
from nksound import sound
from parts import drop


def bubbles(s, rate, seed, lo=320, hi=1500, tau=(.010, .045), rise=(1.15, 1.9), amp=(.25, 1.0)):
    """泡の群れ: 1粒ずつ高さが上へ滑る。水らしさはここで決まる"""
    m, r = n(s), rng(seed)
    p = np.broadcast_to(np.asarray(rate, float), (m,)) / SR
    y = np.zeros(m + n(.4))
    for i in np.nonzero(r.random(m) < p)[0]:
        f = np.exp(r.uniform(np.log(lo), np.log(hi)))
        d = np.exp(r.uniform(np.log(tau[0]), np.log(tau[1]))) * (lo / f) ** .25
        L = min(.35, d * 6)
        t = T(L)
        w = f * (1 + (r.uniform(*rise) - 1) * t / L)
        y[i:i + len(t)] += np.sin(2 * np.pi * np.cumsum(w) / SR) * np.minimum(1, t / .002) * np.exp(-t / d) * r.uniform(*amp) ** 1.5
    return y[:m]


def slap(s, seed, weight=1.0, bright=1.0):
    """水面を打つ音: 硬い頭 → 胴の膨らみ → 飛沫"""
    head = bp(noise(s, seed, .3), 700, 5200) * hit(s, .0008, .012) * 1.5 * bright
    body = tvf(noise(s, seed + 1, .6), 160, 500 + 2600 * np.exp(-T(s) / .06), slope=20, res=7) * hit(s, .004, .07 * weight + .02) * 1.7
    spray = tvf(noise(s, seed + 2, .1), 1800, 7800 - 3600 * T(s) / s) * env(s, (0, 0), (.02, .7), (.10, .35), (s, 0), curve=1.7) * .55
    return head + body + spray


def torrent(s, seed, c=520, busy=60):
    """流れ続ける水の胴"""
    a = tvf(noise(s, seed, .7), 130, c * (1 + .35 * np.sin(2 * np.pi * .9 * T(s) + seed)), slope=16, res=8) * wobble(s, 9, .45, seed + 1)
    b = bp(noise(s, seed + 2, .3), 1100, 5200) * wobble(s, 17, .7, seed + 3) * .30
    return a * 1.2 + b + bubbles(s, busy, seed + 4) * .55


# ---------------------------------------------------------------- 水弾

@sound('suiton.suidan.shot', ja='水の玉を吹く', en='Water bullet spat', var=3, dist=28)
def _(k):
    s = .42
    pop = sine(glide(s, 210 + 20 * k, 760 + 60 * k, .035)) * hit(s, .002, .038) * 1.1  # 口をすぼめて押し出す
    jet = tvf(noise(s, 2000 + 10 * k, .3), 700, 3800 - 5200 * T(s)) * env(s, (0, 0), (.012, 1), (.10, .4), (s, 0), curve=1.5) * .8
    return drive(pop + jet + bubbles(s, 50, 2003 + k, 500, 1900) * swell(s, .15, 1, 2) * .7, 1.5)


@sound('suiton.suidan.splash', ja='水玉がはじける', en='Water bullet bursts', var=3, dist=32)
def _(k):
    s = .85
    rain = bubbles(s, np.interp(T(s), [0, .1, s], [20, 90, 6]), 2020 + k, 600, 2600, (.006, .02)) * .8
    return drive(slap(s, 2010 + 10 * k, .8) + rain, 1.6)


# ---------------------------------------------------------------- 水刃

@sound('suiton.suijin.slice', ja='水の糸が薙ぐ', en='Water edge sweeps', var=2, dist=40)
def _(k):
    s = .95
    t = T(s)
    e = env(s, (0, 0), (.03, .8), (.17, 1), (.30, .35), (.5, .1), (s, 0), curve=1.3)
    c = 2300 + 2600 * np.exp(-((t - .15) / .09) ** 2)
    hiss = tvf(noise(s, 2040 + k), c * .55, c * 1.5, slope=26, res=11) * e * 1.3
    ring = tvf(noise(s, 2044 + k), 5200, 9800, res=8) * env(s, (0, 0), (.1, .4), (.2, .6), (.42, 0), (s, 0))
    body = tvf(noise(s, 2047 + k, .8), 190, 900) * e * 1.2
    veil = bubbles(s, np.interp(t, [0, .3, .5, s], [0, 20, 110, 20]), 2050 + k, 900, 3200, (.004, .014)) * .55
    return drive(hiss + ring * .5 + body + veil, 1.6)


@sound('suiton.suijin.cut', ja='水の刃が断つ', en='Water edge cuts', var=3, dist=32)
def _(k):
    s = .5
    x = tvf(noise(s, 2060 + k, .1), 900, 6400 * np.exp(-T(s) / .12) + 900, res=8) * hit(s, .0006, .045) * 1.8
    return drive(x + slap(s, 2064 + 5 * k, .5, 1.3) * .8 + bubbles(s, 40, 2069 + k, 700, 2400, (.005, .015)) * .5, 1.8)


# ---------------------------------------------------------------- 水牢珠

@sound('suiton.suiroushu.cast', ja='水が珠に閉じる', en='Water closes into an orb', dist=36)
def _(k):
    s = 1.25
    t = T(s)
    c = 260 + 1500 * np.clip(t / .42, 0, 1) ** 1.6
    rise = tvf(noise(s, 2100, .5), c * .45, c * 1.5, slope=20, res=9) * env(s, (0, 0), (.05, .55), (.42, 1), (.52, .15), (s, 0), curve=1.2) * 1.5
    gulp = sine(glide(s, 150, 520, .16)) * env(s, (0, 0), (.30, 0), (.44, .9), (.60, .2), (s, 0)) * .9  # 頭上で閉じる一呑み
    pre = slap(s, 2104, .7) * .8
    shut = np.roll(slap(s, 2108, 1.2, .7), n(.43)) * 1.0
    shut[:n(.43)] = 0
    return drive(rise + gulp + pre + shut + bubbles(s, np.interp(t, [0, .4, .6, s], [20, 60, 90, 25]), 2112) * .6, 1.6)


@sound('suiton.suiroushu.loop', ja='珠の中で泡が昇る', en='Bubbles rise in the orb', loop=True, dist=28, vol=.85)
def _(k):
    s = 4.4
    deep = tvf(noise(s, 2120, .9), 170, 420 + 90 * np.sin(2 * np.pi * .7 * T(s)), slope=22, res=9) * wobble(s, 5, .4, 2121) * .9
    run = bp(noise(s, 2122, .2), 1300, 4200) * wobble(s, 13, .75, 2123) * .16
    return loop(drive(deep + run + bubbles(s, 26, 2124, 240, 900, (.02, .06)) * .9, 1.3), .5)


@sound('suiton.suiroushu.fall', ja='水の珠が崩れ落ちる', en='Water orb collapses', dist=44)
def _(k):
    s = 1.9
    t = T(s)
    boom = sine(glide(s, 170, 62, .08)) * hit(s, .002, .16) * .9
    wave = tvf(noise(s, 2130, .6), 200, 700 + 2400 * np.exp(-t / .25), slope=18, res=6) * env(s, (0, 0), (.04, 1), (.35, .6), (s, 0), curve=1.8) * 1.5
    rain = bubbles(s, np.interp(t, [0, .15, .5, s], [30, 130, 70, 5]), 2131, 500, 2600, (.006, .026)) * .85
    return drive(slap(s, 2133, 1.8) * 1.3 + boom + wave + rain, 1.8)


# ---------------------------------------------------------------- 霧隠れ

@sound('suiton.kirigakushi.cast', ja='霧が湧きわたる', en='Mist wells up', dist=40)
def _(k):
    s = 2.4
    t = T(s)
    breath = tvf(noise(s, 2200, .55), 260 + 500 * np.exp(-t / .5), 900 + 3200 * np.exp(-t / .45), slope=16, res=5) * env(s, (0, 0), (.10, 1), (.55, .62), (s, 0), curve=1.7) * 1.6
    chime = sum(sine(np.full(n(s), f)) * hit(s, .004, d) * a for f, d, a in ((587, .7, .34), (881, .5, .20), (1318, .35, .11)))  # 水琴窟の一滴
    drip = bubbles(s, np.interp(t, [0, .2, .9, s], [22, 40, 10, 2]), 2203, 500, 1600, (.01, .04)) * .5
    return drive(breath + chime + drip, 1.5)


@sound('suiton.kirigakushi.loop', ja='霧がたなびく', en='Mist drifts', loop=True, dist=26, vol=.8)
def _(k):
    s = 6.0
    t = T(s)
    air = tvf(noise(s, 2210, .6), 260 + 60 * np.sin(2 * np.pi * t / 3), 900 + 320 * np.sin(2 * np.pi * t / 2.3), slope=20, res=6) * wobble(s, 2.2, .55, 2211)
    drip = bubbles(s, 2.2, 2212, 700, 1700, (.02, .05)) * .7
    return loop(drive(air + drip, 1.15), .7)


@sound('suiton.kirigakushi.ambush', ja='霧の中から斬りつける', en='Strike from the mist', dist=30)
def _(k):
    s = .8
    t = T(s)
    cut = tvf(noise(s, 2220, .2), 900 + 3000 * np.exp(-t / .05), 2200 + 6000 * np.exp(-t / .07), slope=20, res=5) * hit(s, .003, .09) * 1.4
    body = sine(glide(s, 520, 190, .05)) * hit(s, .002, .07) * .9
    return drive(cut + body + slap(s, 2222, .9) * .7, 1.8)


# ---------------------------------------------------------------- 波乗り

@sound('suiton.naminori.rise', ja='波が足元から持ち上がる', en='Wave rises underfoot', dist=40)
def _(k):
    s = 1.5
    t = T(s)
    c = 240 + 1300 * np.clip(t / .5, 0, 1) ** 1.4
    up = tvf(noise(s, 2300, .6), c * .5, c * 2.0, slope=18, res=7) * env(s, (0, 0), (.06, .5), (.45, 1), (.8, .5), (s, 0), curve=1.4) * 1.6
    crest = bp(noise(s, 2301), 1400, 4500) * env(s, (0, 0), (.35, .1), (.55, .7), (s, 0), curve=1.8) * .6
    return drive(up + crest + slap(s, 2303, 1.4) * .9 + bubbles(s, 60, 2304, 350, 1500) * .5, 1.6)


@sound('suiton.naminori.loop', ja='波が走る', en='Wave rushes', loop=True, dist=34)
def _(k):
    s = 4.4
    t = T(s)
    roll = tvf(noise(s, 2310, .75), 200, 760 + 160 * np.sin(2 * np.pi * t / 1.1), slope=18, res=7) * wobble(s, 4, .35, 2311) * 1.3
    foam = bp(noise(s, 2312, .1), 1500, 4600) * wobble(s, 17, .5, 2313) * .42
    return loop(drive(roll + foam + bubbles(s, 30, 2314, 400, 1500) * .5, 1.4), .5)


@sound('suiton.naminori.fall', ja='波が崩れる', en='Wave breaks', dist=38)
def _(k):
    s = 1.8
    t = T(s)
    crash = tvf(noise(s, 2320, .6), 230, 900 + 2600 * np.exp(-t / .22), slope=18, res=6) * env(s, (0, 0), (.05, 1), (.4, .5), (s, 0), curve=1.8) * 1.5
    return drive(slap(s, 2322, 1.3) + crash + bubbles(s, np.interp(t, [0, .3, s], [70, 60, 4]), 2323, 450, 2200, (.008, .03)) * .7, 1.6)


# ---------------------------------------------------------------- 水鏡

def suikin(s, f, d, a, at=0.0):
    """水琴窟の一滴: 澄んだ響きが甕の中で揺れる"""
    t = T(s) - at
    on = (t >= 0) * np.exp(-np.maximum(t, 0) / d) * np.minimum(1, np.maximum(t, 0) / .003)
    return sum(np.sin(2 * np.pi * f * r * np.maximum(t, 0)) * on ** p * g for r, p, g in ((1, 1, 1), (1.503, 1.3, .42), (2.76, 2, .30), (4.1, 3, .14))) * a


@sound('suiton.mizukagami.rise', ja='水の鏡が立ち上がる', en='Water mirror rises', dist=36)
def _(k):
    s = 1.9
    t = T(s)
    c = 300 + 1700 * np.clip(t / .40, 0, 1) ** 1.3
    up = tvf(noise(s, 2400, .5), c * .5, c * 1.7, slope=18, res=8) * env(s, (0, 0), (.04, .6), (.36, 1), (.50, .22), (s, 0), curve=1.5) * 1.4
    still = suikin(s, 587, .55, .50, .40) + suikin(s, 880, .40, .24, .47)  # 面が静まる
    return drive(up + slap(s, 2403, .8) * .8 + still + bubbles(s, np.interp(t, [0, .4, .6, s], [50, 70, 12, 2]), 2405, 500, 1900) * .5, 1.5)


@sound('suiton.mizukagami.loop', ja='水鏡が静かに揺れる', en='Water mirror shimmers', loop=True, dist=20, vol=.7)
def _(k):
    s = 5.0
    run = tvf(noise(s, 2410, .6), 320, 1000 + 160 * np.sin(2 * np.pi * T(s) / 2.5), slope=20, res=7) * wobble(s, 4, .5, 2411) * .8
    drops = suikin(s, 784, .30, .16, .7) + suikin(s, 1047, .26, .12, 2.4) + suikin(s, 659, .30, .14, 3.5)
    return loop(drive(run + drops + bubbles(s, 9, 2412, 600, 1700) * .5, 1.2), .6)


@sound('suiton.mizukagami.shine', ja='水鏡が映し返す', en='Water mirror returns the blow', var=3, dist=40)
def _(k):
    s = 1.2
    f = (740, 831, 660)[k % 3]
    ring = suikin(s, f, .34, .85) + suikin(s, f * 1.335, .22, .34, .03)
    return drive(ring + slap(s, 2420 + 5 * k, .7, 1.4) * 1.0 + bubbles(s, np.interp(T(s), [0, .1, s], [70, 60, 3]), 2424 + k, 700, 2600, (.006, .02)) * .6, 1.6)


@sound('suiton.mizukagami.clone', ja='映った姿が歩み出る', en='Reflection steps out', dist=30)
def _(k):
    s = .75
    t = T(s)
    pull = tvf(noise(s, 2430, .5), 260 + 900 * t / s, 900 + 3600 * np.clip(t / .25, 0, 1) ** 2, slope=20, res=9) * env(s, (0, 0), (.22, 1), (.30, .3), (s, 0), curve=1.4) * 1.4
    gulp = sine(glide(s, 520, 190, .12)) * env(s, (0, 0), (.02, .8), (.24, .4), (s, 0)) * .7
    return drive(pull + gulp + bubbles(s, 60, 2433, 420, 1500) * .5, 1.6)


@sound('suiton.mizukagami.fall', ja='水鏡が崩れ落ちる', en='Water mirror collapses', dist=36)
def _(k):
    s = 1.7
    t = T(s)
    sheet = tvf(noise(s, 2440, .5), 260, 800 + 3000 * np.exp(-t / .20), slope=18, res=6) * env(s, (0, 0), (.06, .8), (.22, 1), (.5, .3), (s, 0), curve=1.7) * 1.4
    hitw = np.roll(slap(s, 2443, 1.2), n(.16))
    hitw[:n(.16)] = 0
    return drive(suikin(s, 494, .35, .35) + sheet + hitw * 1.1 + bubbles(s, np.interp(t, [0, .2, .6, s], [20, 110, 40, 4]), 2446, 500, 2400, (.006, .026)) * .7, 1.6)
