"""水遁。素材は「泡（上へ滑る短い正弦）」「砕ける飛沫」「うねる水の胴」"""
import band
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


# ---------------------------------------------------------------- 渦潮

def later(y, sec):
    """sec だけ遅らせる（長さはそのまま）"""
    k = n(sec)
    z = np.zeros_like(y)
    z[k:] = y[:len(y) - k]
    return z


def growl(s, f, seed, rough=.5):
    """水を含んだ喉鳴り: 低い声の倍音を、泡の粒で震わせる"""
    f = np.broadcast_to(np.asarray(f, float), (n(s),))
    ph = 2 * np.pi * np.cumsum(f) / SR
    v = sum(np.sin(ph * k + k) / k ** .75 for k in range(1, 12))
    return v * (1 - rough + rough * wobble(s, 34, 1, seed)) * .35


@sound('suiton.uzushio.cast', ja='水脈が地を走る', en='Water races underground', dist=36)
def _(k):
    s = 1.1
    t = T(s)
    c = 320 + 900 * np.clip(t / .35, 0, 1)
    run = tvf(noise(s, 2500, .6), c * .5, c * 1.9, slope=18, res=8) * env(s, (0, 0), (.05, .9), (.30, 1), (.55, .25), (s, 0), curve=1.4) * 1.5
    crack = bp(noise(s, 2501, .2), 900, 3800) * wobble(s, 38, 1, 2502) * env(s, (0, .8), (.35, .6), (.6, 0), (s, 0)) * .8
    return drive(slap(s, 2503, .9) * 1.1 + run + crack + bubbles(s, np.interp(t, [0, .3, s], [60, 90, 6]), 2504, 380, 1500) * .6, 1.6)


@sound('suiton.uzushio.open', ja='大地が渦に変わる', en='Ground turns to whirlpool', dist=56)
def _(k):
    s = 2.2
    t = T(s)
    boom = sine(glide(s, 190, 74, .12)) * hit(s, .003, .22) * .8
    # 回りながら開く: 高さと強さが二度うねる
    c = 420 + 520 * np.exp(-t / .7) + 200 * np.sin(2 * np.pi * 2.1 * t)
    whirl = tvf(noise(s, 2510, .6), c * .5, c * 2, slope=18, res=8) * (.7 + .3 * np.sin(2 * np.pi * 2.1 * t)) * env(s, (0, 0), (.07, 1), (.8, .7), (s, 0), curve=1.5) * 1.6
    spray = bp(noise(s, 2511), 1500, 5200) * env(s, (0, 0), (.03, .8), (.35, .4), (s, 0), curve=1.8) * .55
    return drive(slap(s, 2512, 1.8) * 1.2 + boom + whirl + spray + bubbles(s, 90, 2513, 380, 1900) * .55, 1.8)


@sound('suiton.uzushio.loop', ja='渦潮が轟々と巻く', en='Maelstrom churns', loop=True, dist=46)
def _(k):
    s = 5.0
    t = T(s)
    # 三本の波頭が通り過ぎるうねり
    beat = .62 + .38 * np.maximum(0, np.sin(2 * np.pi * t * .8 - .9 * np.sin(2 * np.pi * t * .8))) ** 1.3
    roll = tvf(noise(s, 2520, .7), 210, 620 + 300 * beat, slope=18, res=7) * beat * 1.4
    foam = bp(noise(s, 2521, .1), 1500, 4800) * beat ** 2 * wobble(s, 15, .4, 2522) * .5
    throat = tvf(noise(s, 2523, .5), 280, 430 + 50 * np.sin(2 * np.pi * t * .4), slope=26, res=14) * .55  # 芯が空気を吸う唸り
    return loop(drive(roll + foam + throat + bubbles(s, 34, 2524, 300, 1300, (.012, .05)) * .6, 1.5), .5)


@sound('suiton.uzushio.gulp', ja='渦が息を呑む', en='Maelstrom draws in', dist=46)
def _(k):
    s = .75
    t = T(s)
    c = 380 + 1900 * (t / s) ** 2
    pull = tvf(noise(s, 2530, .5), c * .55, c * 1.7, slope=20, res=11) * env(s, (0, .15), (.38, 1), (.44, .1), (s, 0), curve=.8) * 1.7
    gulp = sine(glide(s, 680, 150, .16)) * env(s, (0, 0), (.05, .7), (.36, .9), (.46, 0), (s, 0)) * .9
    return drive(pull + gulp + bubbles(s, 70, 2532, 300, 900, (.02, .06)) * .7, 1.7)


@sound('suiton.uzushio.erupt', ja='潮が天へ噴き上がる', en='Water column erupts', dist=80)
def _(k):
    s = 3.2
    t = T(s)
    boom = sine(glide(s, 210, 60, .12)) * hit(s, .002, .26) * 1.0
    taiko = sine(glide(s, 320, 172, .05)) * hit(s, .001, .13) * .8
    c = 700 + 2600 * np.exp(-((t - .16) / .22) ** 2)
    jet = tvf(noise(s, 2540, .5), c * .32, c * 1.9, slope=16, res=6) * env(s, (0, 0), (.03, 1), (.45, .8), (.9, .25), (s, 0), curve=1.5) * 1.7
    land = later(slap(s, 2541, 2.0, .8), 1.12) * 1.1
    rain = bubbles(s, np.interp(t, [0, .5, 1.1, 1.5, s], [30, 40, 130, 100, 8]), 2542, 600, 2900, (.005, .02)) * .8
    return drive(slap(s, 2543, 2.0, 1.2) * 1.4 + boom + taiko + jet + land + rain, 1.9)


# ---------------------------------------------------------------- 水龍昇天

@sound('suiton.suiryuu_shouten.call', ja='地の底で水脈が目覚める', en='Water vein awakens', dist=36)
def _(k):
    s = 1.0
    t = T(s)
    bell = suikin(s, 392, .5, .5, .02) + suikin(s, 587, .35, .25, .06)
    c = 300 + 1500 * np.clip(t / .22, 0, 1) ** 1.6
    up = tvf(noise(s, 2600, .6), c * .5, c * 1.6, slope=20, res=9) * env(s, (0, .1), (.18, 1), (.34, .25), (s, 0), curve=1.2) * 1.4
    return drive(bell + up + bubbles(s, 70, 2602, 280, 1000, (.015, .05)) * .7, 1.5)


@sound('suiton.suiryuu_shouten.rise', ja='水龍が地を割って昇る', en='Water dragon bursts forth', dist=96)
def _(k):
    s = 3.4
    t = T(s)
    boom = sine(glide(s, 190, 64, .10)) * hit(s, .002, .22) * .9
    c = 520 + 1500 * np.clip(t / .8, 0, 1) - 900 * np.clip((t - .9) / 1.5, 0, 1)
    climb = tvf(noise(s, 2610, .55), c * .45, c * 1.9, slope=17, res=8) * env(s, (0, 0), (.04, 1), (.9, .85), (s, 0), curve=1.4) * 1.5
    voice = growl(s, 118 + 70 * np.clip(t / .5, 0, 1) - 40 * np.clip((t - .6) / 1.2, 0, 1), 2611, .55)
    voice = tvf(voice, 220, 900 + 1500 * np.exp(-((t - .4) / .3) ** 2), slope=16, res=8) * env(s, (0, 0), (.10, .6), (.45, 1), (1.2, .2), (s, 0)) * 1.4
    # 頭上を過ぎていく胴: 近づいて遠ざかる唸り
    near = np.exp(-((t - .62) / .34) ** 2)
    over = tvf(noise(s, 2614, .7), 260 + 260 * near, 700 + 2100 * near, slope=17, res=9) * near * wobble(s, 11, .45, 2615) * 1.5
    return drive(over + slap(s, 2612, 2.0, 1.1) * 1.3 + boom + climb + voice + bubbles(s, np.interp(t, [0, .3, s], [120, 90, 10]), 2613, 420, 2200) * .55, 1.8)


@sound('suiton.suiryuu_shouten.loop', ja='水龍が宙を泳ぐ', en='Water dragon swims', loop=True, dist=48)
def _(k):
    s = 4.0
    t = T(s)
    sway = .65 + .35 * np.sin(2 * np.pi * t * .75)
    flow = tvf(noise(s, 2620, .6), 240, 760 + 380 * sway, slope=18, res=8) * sway * 1.3
    spray = bp(noise(s, 2621, .1), 1700, 5000) * wobble(s, 16, .6, 2622) * .4
    purr = tvf(growl(s, np.full(n(s), 92.) + 7 * np.sin(2 * np.pi * t * .75), 2623, .7), 230, 820, slope=18, res=7) * .55
    return loop(drive(flow + spray + purr + bubbles(s, 40, 2624, 350, 1500) * .5, 1.5), .5)


@sound('suiton.suiryuu_shouten.roar', ja='水龍が天に吼える', en='Water dragon roars', dist=110)
def _(k):
    s = 2.6
    t = T(s)
    f = 96 + 150 * np.clip(t / .28, 0, 1) ** .8 - 105 * np.clip((t - .55) / 1.3, 0, 1)
    f = f * (1 + .035 * np.sin(2 * np.pi * 7.3 * t))
    g = growl(s, f, 2630, .45) + .6 * growl(s, f * 1.498, 2631, .6)
    form = 620 + 900 * np.exp(-((t - .38) / .30) ** 2)
    throat = tvf(g, form * .42, form * 1.35, slope=15, res=10) * 1.9 + tvf(g, 1700, 3600, slope=18, res=6) * .55
    e = env(s, (0, 0), (.06, .45), (.30, 1), (.85, .85), (1.6, .18), (s, 0), curve=1.3)
    breath = tvf(noise(s, 2632, .3), 700, 2300 + 1400 * np.exp(-((t - .4) / .3) ** 2), res=6) * e * .7
    gong = sum(sine(np.full(n(s), q)) * hit(s, .004, d) * a for q, d, a in ((172, 1.0, .30), (263, .8, .22), (411, .55, .14)))  # 遠くの銅鑼
    return drive(throat * e + breath + gong + bubbles(s, 60, 2633, 300, 1100, (.015, .05)) * e * .6, 2.0)


@sound('suiton.suiryuu_shouten.dive', ja='水龍が真っ逆さまに落ちる', en='Water dragon plunges', dist=80)
def _(k):
    s = .80
    t = T(s)
    c = 900 + 2600 * (t / s) ** 1.7
    fall = tvf(noise(s, 2640, .4), c * .4, c * 1.5, slope=18, res=9) * env(s, (0, .05), (.40, 1), (.46, .3), (s, 0), curve=.9) * 1.7
    cry = tvf(growl(s, 150 + 240 * t / s, 2641, .5), 380, 1900, slope=16, res=8) * env(s, (0, .2), (.38, 1), (.5, 0), (s, 0)) * 1.1
    return drive(fall + cry, 1.7)


@sound('suiton.suiryuu_shouten.swallow', ja='水龍が獲物を呑み込む', en='Water dragon swallows prey', dist=100)
def _(k):
    s = 3.0
    t = T(s)
    boom = sine(glide(s, 230, 52, .11)) * hit(s, .0015, .30) * 1.1
    taiko = sine(glide(s, 350, 165, .05)) * hit(s, .001, .15) * 1.0
    jaw = bp(noise(s, 2650, 0), 1200, 5200) * hit(s, .0005, .022) * 1.6
    wave = tvf(noise(s, 2651, .6), 210, 780 + 3000 * np.exp(-t / .28), slope=17, res=6) * env(s, (0, 0), (.03, 1), (.7, .62), (1.3, .25), (s, 0), curve=1.6) * 1.7
    gulps = sum(later(sine(glide(s, 470 - 45 * i, 165, .10)) * hit(s, .006, .10), .22 + .17 * i) * .55 for i in range(5))  # 胴が流れ込む喉の音
    rain = bubbles(s, np.interp(t, [0, .2, .8, s], [40, 150, 90, 6]), 2653, 480, 2600, (.006, .028)) * .75
    return drive(slap(s, 2654, 2.3, 1.2) * 1.4 + boom + taiko + jaw + wave + gulps + rain, 2.0)


@sound('suiton.suiryuu_shouten.geyser', ja='地の底から潮が返る', en='Water surges back up', dist=90)
def _(k):
    s = 3.6
    t = T(s)
    c = 600 + 2300 * np.exp(-((t - .12) / .20) ** 2)
    jet = tvf(noise(s, 2660, .5), c * .35, c * 1.8, slope=16, res=7) * env(s, (0, 0), (.03, 1), (.35, .7), (.8, .15), (s, 0), curve=1.5) * 1.5
    rain = bubbles(s, np.interp(t, [0, .6, 1.1, s], [30, 90, 110, 12]), 2662, 800, 3200, (.004, .016)) * .8
    hiss = bp(noise(s, 2663, .1), 2200, 6000) * env(s, (0, 0), (.6, .30), (1.4, .22), (s, 0)) * .4
    clear = sum(suikin(s, f, .16, .55, at) for f, at in ((587, 1.05), (784, 1.30), (880, 1.52), (1175, 1.80), (1568, 2.15)))  # 空が晴れ、虹が渡る
    return drive(clear + slap(s, 2664, 1.5) * 1.2 + jet + rain + hiss, 1.7)


# ---------------------------------------------------------------- 大海嘯

@sound('suiton.daikaishou.cast', ja='海を吸い込み、吐き出す', en='Drawing in and spewing the sea', dist=40)
def _(k):
    s = 1.35
    t = T(s)
    c = 420 + 1500 * np.clip(t / .26, 0, 1)
    draw = tvf(noise(s, 2700, .3), c * .6, c * 1.9, slope=18, res=8) * env(s, (0, .1), (.24, .8), (.29, 0), (s, 0)) * 1.0
    gush = later(tvf(noise(s, 2701, .5), 240, 2600 * np.exp(-t / .5) + 700, slope=17, res=7) * env(s, (0, 0), (.02, 1), (.35, .8), (.9, .15), (s, 0)) * 1.5, .27)[:n(s)]
    swell_ = later(sine(glide(s, 120, 240, .5)) * env(s, (0, 0), (.4, .7), (.9, 0), (s, 0)) * .6, .27)[:n(s)]
    return drive(draw + gush + swell_ + bubbles(s, np.interp(t, [0, .3, s], [10, 120, 60]), 2702, 260, 1200, (.015, .05)) * .7, 1.6)


@sound('suiton.daikaishou.loop', ja='口から海があふれ出る', en='The sea pours from the mouth', loop=True, dist=36)
def _(k):
    s = 3.0
    return loop(drive(torrent(s, 2710, 900, 90) * 1.1 + bp(noise(s, 2715, .2), 600, 2600) * wobble(s, 12, .4, 2716) * .5, 1.6), .5)


@sound('suiton.daikaishou.rise', ja='大波が立ち上がる', en='Great wave rears up', dist=100)
def _(k):
    s = 3.0
    t = T(s)
    boom = sine(glide(s, 175, 70, .20)) * hit(s, .003, .32) * 1.0
    taiko = sum(later(sine(glide(s, 330, 150, .05)) * hit(s, .001, .16), at) * a for at, a in ((0, 1.0), (.21, .55), (.42, .8)))
    c = 300 + 2300 * np.clip(t / .75, 0, 1) ** 1.4
    wall = tvf(noise(s, 2720, .6), c * .3, c * 1.5, slope=16, res=7) * env(s, (0, 0), (.08, .7), (.75, 1), (1.4, .5), (s, 0), curve=1.3) * 1.6
    gravel = bp(noise(s, 2721, .2), 380, 1500) * wobble(s, 23, .8, 2722) * env(s, (0, 0), (.1, .8), (1.0, .3), (s, 0)) * .9  # 巻き込まれた石
    return drive(boom + taiko * .9 + wall + gravel + bubbles(s, 90, 2723, 300, 1500) * .5, 1.9)


@sound('suiton.daikaishou.roar', ja='大波が町を呑んで走る', en='Great wave roars onward', loop=True, dist=90)
def _(k):
    s = 4.0
    t = T(s)
    a = tvf(noise(s, 2730, .7), 170, 900 + 260 * np.sin(2 * np.pi * t * .5), slope=16, res=6) * wobble(s, 7, .4, 2731) * 1.5
    b = bp(noise(s, 2732, .2), 1500, 5200) * wobble(s, 19, .7, 2733) * .45
    stones = bp(noise(s, 2734, .1), 420, 1300) * wobble(s, 29, .9, 2735) * .7
    return loop(drive(a + b + stones + bubbles(s, 70, 2736, 250, 1300) * .5, 1.7), .6)


@sound('suiton.daikaishou.hit', ja='大波にさらわれる', en='Swept away by the wave', var=3, dist=44)
def _(k):
    s = 1.0
    thump = sine(glide(s, 260 + 20 * k, 90, .06)) * hit(s, .001, .12) * 1.1
    return drive(slap(s, 2740 + 7 * k, 1.4, 1.1) * 1.3 + thump + bubbles(s, np.interp(T(s), [0, .1, s], [60, 140, 20]), 2745 + 7 * k, 260, 1400, (.012, .04)) * .8, 1.8)


@sound('suiton.daikaishou.break', ja='大波が砕け散る', en='Great wave breaks', dist=110)
def _(k):
    s = 4.0
    t = T(s)
    crack = bp(noise(s, 2750, 0), 1400, 6000) * hit(s, .0006, .045) * 1.7
    boom = sine(glide(s, 210, 58, .13)) * hit(s, .0015, .36) * 1.1
    c = 700 + 3600 * np.exp(-t / .35)
    body = tvf(noise(s, 2751, .6), 200, c, slope=16, res=6) * env(s, (0, 0), (.02, 1), (.5, .75), (1.4, .22), (s, 0), curve=1.5) * 1.7
    second = later(slap(s, 2752, 1.8, .8) * .9, .34)[:n(s)]
    hiss = bp(noise(s, 2753, .1), 2400, 7000) * env(s, (0, 0), (.4, .4), (1.8, .25), (s, 0)) * .5  # 引いていく泡
    rain = bubbles(s, np.interp(t, [0, .3, 1.0, s], [60, 160, 90, 8]), 2754, 500, 3000, (.005, .022)) * .8
    return drive(crack + boom + body + second + hiss + rain, 2.0)


@sound('suiton.daikaishou.sea', ja='沈んだ町に波が寄せる', en='Waves lap over the flooded town', loop=True, dist=34, vol=.7)
def _(k):
    s = 6.0
    t = T(s)
    e = .35 + .65 * np.clip(np.sin(2 * np.pi * t / 3), 0, 1) ** 1.5
    lap = tvf(noise(s, 2760, .4), 320, 900 + 1300 * e, slope=20, res=7) * e * .8
    creak = tvf(growl(s, 190 + 30 * np.sin(2 * np.pi * t / 3), 2761, .4), 500, 1400, slope=20, res=9) * np.clip(np.sin(2 * np.pi * t / 6 - 1.2), 0, 1) ** 6 * .30  # 流木の軋み
    return loop(drive(lap + creak + bubbles(s, 22, 2762, 420, 1500) * .7, 1.3), .7)


# ---------------------------------------------------------------- 海皇・群鯱

def orca_call(s, pts, seed, buzz=.35):
    """鯱の声: 節をつけて滑る笛と、その下で速く刻む脈"""
    t = T(s)
    f = np.interp(t, [p[0] for p in pts], [p[1] for p in pts])
    f = f * (1 + .012 * np.sin(2 * np.pi * 11 * t + seed))
    ph = 2 * np.pi * np.cumsum(f) / SR
    whistle = np.sin(ph) + .35 * np.sin(2 * ph + .4) + .14 * np.sin(3 * ph)
    pulse = .5 + .5 * np.sin(2 * np.pi * np.cumsum(f * .11) / SR)
    a = np.interp(t, [p[0] for p in pts], [p[2] for p in pts])
    return whistle * (1 - buzz + buzz * pulse) * a


@sound('suiton.kaiou_gunko.call', ja='柏手が海を呼ぶ', en='A clap summons the sea', dist=60)
def _(k):
    s = 2.0
    t = T(s)
    clap = bp(noise(s, 2800, 0), 900, 4200) * hit(s, .0005, .018) * 1.9 + sine(glide(s, 520, 300, .03)) * hit(s, .001, .05)
    bell = suikin(s, 294, .7, .7, .03) + suikin(s, 440, .45, .5, .05) + suikin(s, 587, .3, .35, .08)
    drop_ = later(sine(glide(s, 480, 980, .05)) * hit(s, .002, .07), .20)[:n(s)] * .7
    deep = tvf(noise(s, 2801, .7), 160, 480 + 500 * t / s, slope=18, res=8) * env(s, (0, 0), (.25, .2), (1.2, .9), (s, 0)) * 1.1
    return drive(clap + bell + drop_ + deep, 1.6)


@sound('suiton.kaiou_gunko.rise', ja='大地が海に変わり盛り上がる', en='The land swells into a sea', dist=120)
def _(k):
    s = 4.0
    t = T(s)
    boom = sine(glide(s, 150, 58, .35)) * hit(s, .004, .55) * 1.1
    taiko = sum(later(sine(glide(s, 300, 140, .05)) * hit(s, .001, .18), at) * a for at, a in ((0, 1.0), (.30, .7), (.52, .7), (.70, 1.0)))
    c = 260 + 1900 * np.clip(t / .9, 0, 1) ** 1.3 - 900 * np.clip((t - 1.2) / 2, 0, 1)
    sea = tvf(noise(s, 2810, .6), c * .35, c * 1.6, slope=16, res=7) * env(s, (0, 0), (.10, .7), (.9, 1), (2.0, .45), (s, 0), curve=1.3) * 1.7
    fall = later(tvf(noise(s, 2811, .4), 380, 3200, slope=16, res=5) * env(s, (0, 0), (.05, 1), (.5, .5), (1.6, 0), (s, 0)), .95)[:n(s)] * .9  # 外縁の波が崩れる
    return drive(boom + taiko * .9 + sea + fall + bubbles(s, np.interp(t, [0, .8, s], [60, 160, 30]), 2813, 260, 1600, (.01, .04)) * .6, 1.9)


@sound('suiton.kaiou_gunko.loop', ja='海がうねり、鯱が鳴き交わす', en='The sea heaves, orcas call', loop=True, dist=60)
def _(k):
    s = 8.0
    t = T(s)
    e = .55 + .45 * np.sin(2 * np.pi * t / 4)
    sea = tvf(noise(s, 2820, .6), 190, 640 + 560 * e, slope=17, res=7) * (.5 + .5 * e) * 1.2
    spray = bp(noise(s, 2821, .1), 1800, 5200) * wobble(s, 9, .6, 2822) * (.3 + .7 * e) * .28
    far = np.zeros(n(s))
    for i, (at, base) in enumerate(((.9, 880), (2.2, 1180), (4.6, 760), (6.0, 1040))):
        w = orca_call(.9, [(0, base, 0), (.08, base * 1.25, .8), (.4, base * 1.05, 1), (.7, base * 1.5, .6), (.9, base * 1.6, 0)], i, .5)
        far[n(at):n(at) + len(w)] += w * (.20 if i % 2 else .28)
    return loop(drive(sea + spray + reverb(far, .8, tail=False)[:n(s)] + bubbles(s, 30, 2823, 300, 1300) * .5, 1.4), .8)


@sound('suiton.kaiou_gunko.song', ja='海の皇が高く鳴く', en='The sovereign orca sings', dist=130)
def _(k):
    s = 2.8
    t = T(s)
    a = orca_call(s, [(0, 420, 0), (.10, 560, .9), (.55, 610, 1), (.95, 1240, 1), (1.25, 1420, .8), (1.6, 900, .7), (2.1, 520, .35), (s, 460, 0)], 1, .45)
    b = orca_call(s, [(0, 300, 0), (.18, 330, .6), (.8, 300, .8), (1.4, 260, .5), (2.2, 230, 0), (s, 230, 0)], 4, .75)
    blow = tvf(noise(s, 2830, .2), 700, 4200, slope=16, res=5) * env(s, (0, 0), (.03, 1), (.30, .25), (.7, 0), (s, 0)) * .8  # 潮吹き
    gong = sum(sine(np.full(n(s), q)) * hit(s, .004, d) * g for q, d, g in ((131, 1.3, .30), (208, 1.0, .22), (331, .7, .14)))
    return drive(a * .85 + b * .7 + blow + gong, 1.7)


@sound('suiton.kaiou_gunko.drum', ja='海の太鼓が鳴る', en='The sea-drum beats', var=3, dist=120)
def _(k):
    # 大太鼓の皮 + 胴に溜まった水の返り + 波の輪が走り去る音
    s = 1.9
    t = T(s)
    d = band.odaiko(k)[:n(s)]
    d = np.pad(d, (0, n(s) - len(d)))
    belly = sine(glide(s, 390 - 20 * k, 205 - 8 * k, .07)) * hit(s, .001, .22) * .7 + sine(glide(s, 610, 470, .05)) * hit(s, .001, .08) * .35
    gulp = later(sine(glide(s, 260, 520 + 40 * k, .06)) * hit(s, .004, .09), .09)[:n(s)] * .45
    ring = tvf(noise(s, 2890 + 7 * k, .4), 420, 700 + 2300 * np.exp(-((t - .22) / .25) ** 2), slope=16, res=5) * env(s, (0, 0), (.06, .2), (.24, 1), (.8, .35), (s, 0), curve=1.4) * .75
    skin = bp(noise(s, 2891 + 7 * k, 0), 1300, 3800) * hit(s, .0004, .014) * 1.3
    return drive(hp(d, 170) * 1.0 + belly * 1.7 + gulp * 1.3 + ring * 1.3 + skin, 1.6)


@sound('suiton.kaiou_gunko.leap', ja='鯱が水を破って跳ぶ', en='Orca breaches', var=3, dist=64)
def _(k):
    s = 1.3
    t = T(s)
    jet = tvf(noise(s, 2840 + 5 * k, .4), 320, 900 + 2800 * np.exp(-((t - .10) / .16) ** 2), slope=17, res=7) * env(s, (0, 0), (.03, 1), (.4, .4), (s, 0), curve=1.4) * 1.5
    b = 900 + 170 * k
    cry = later(orca_call(.6, [(0, b, 0), (.05, b * 1.3, .9), (.25, b * 1.9, 1), (.42, b * 1.5, .5), (.6, b * 1.2, 0)], k, .5), .10)
    cry = np.pad(cry, (0, max(0, n(s) - len(cry))))[:n(s)]
    return drive(slap(s, 2842 + 5 * k, 1.0, 1.0) * .8 + jet + cry * .55 + bubbles(s, 60, 2844 + 5 * k, 500, 2300) * .5, 1.7)


@sound('suiton.kaiou_gunko.bite', ja='鯱の顎が閉じる', en='Orca jaws snap shut', var=3, dist=56)
def _(k):
    s = .9
    snap = bp(noise(s, 2850 + 4 * k, 0), 900, 5200) * hit(s, .0004, .016) * 2.0
    teeth = sum(later(bp(noise(s, 2851 + i + 9 * k, 0), 1900, 4200) * hit(s, .0004, .006), .010 + .007 * i) for i in range(4)) * .9
    bone = sine(glide(s, 330 + 25 * k, 120, .045)) * hit(s, .001, .11) * 1.2
    return drive(snap + teeth + bone + slap(s, 2853 + 4 * k, 1.1, .9) * .9 + bubbles(s, 60, 2854 + 4 * k, 300, 1500) * .6, 1.9)


@sound('suiton.kaiou_gunko.splash', ja='巨体が海へ落ちる', en='A great body crashes down', var=3, dist=64)
def _(k):
    s = 1.6
    t = T(s)
    boom = sine(glide(s, 200 - 12 * k, 78, .09)) * hit(s, .002, .20) * 1.1
    rain = bubbles(s, np.interp(t, [0, .2, s], [50, 130, 10]), 2860 + 5 * k, 420, 2400, (.006, .03)) * .8
    return drive(slap(s, 2862 + 5 * k, 1.9, 1.0) * 1.4 + boom + rain, 1.8)


@sound('suiton.kaiou_gunko.draw', ja='海が一点へ引いていく', en='The sea draws inward', dist=100)
def _(k):
    s = 1.35
    t = T(s)
    c = 380 + 2700 * (t / 1.0).clip(0, 1) ** 2
    suck = tvf(noise(s, 2870, .5), c * .4, c * 1.4, slope=18, res=9) * env(s, (0, .15), (.85, 1), (1.0, 0), (s, 0), curve=.8) * 1.6
    calls = sum(later(np.pad(orca_call(.5, [(0, b, 0), (.05, b * 1.1, .7), (.35, b * 1.7, .8), (.5, b * 1.9, 0)], i, .5), (0, n(s))), at)[:n(s)] for i, (at, b) in enumerate(((.05, 700), (.25, 880), (.42, 1050)))) * .35
    return drive(suck + calls + sine(glide(s, 80, 260, 1.0)) * env(s, (0, 0), (.9, .8), (1.0, 0), (s, 0)) * .6, 1.7)


@sound('suiton.kaiou_gunko.column', ja='海が柱となって天を突く', en='The sea erupts skyward', dist=140)
def _(k):
    s = 4.6
    t = T(s)
    crack = bp(noise(s, 2880, 0), 1200, 6000) * hit(s, .0006, .05) * 1.6
    boom = sine(glide(s, 230, 50, .16)) * hit(s, .0015, .5) * 1.2
    taiko = sum(later(sine(glide(s, 340, 150, .05)) * hit(s, .001, .18), at) * a for at, a in ((0, 1.1), (.24, .6), (.48, .8)))
    c = 900 + 3000 * np.exp(-((t - .25) / .45) ** 2)
    jet = tvf(noise(s, 2881, .5), c * .28, c * 1.7, slope=15, res=6) * env(s, (0, 0), (.03, 1), (.9, .8), (1.8, .2), (s, 0), curve=1.4) * 1.7
    host = sum(later(np.pad(orca_call(1.1, [(0, b, 0), (.08, b * 1.2, .8), (.5, b * 1.9, 1), (.8, b * 1.6, .5), (1.1, b * 1.3, 0)], i, .45), (0, n(s))), at)[:n(s)] for i, (at, b) in enumerate(((.10, 560), (.22, 740), (.38, 930)))) * .38
    rain = bubbles(s, np.interp(t, [0, 1.0, 1.8, s], [60, 110, 150, 14]), 2883, 700, 3000, (.004, .02)) * .8
    return drive(crack + boom + taiko * .9 + jet + host + rain, 2.0)


# ================================================================ 追加の二十
# ---------------------------------------------------------------- 海割り

def shou(s, names, seed, breath=.0):
    """笙: 息で満ちていく竹の和音。簧の細い倍音が、わずかにずれてうなる"""
    t = T(s)
    y = np.zeros(n(s))
    for i, nm in enumerate(names):
        f = band.hz(nm)
        for q, g in ((1, 1), (2, .55), (3, .42), (4, .20), (5, .16), (7, .07)):
            if f * q < 7000:
                y += np.sin(2 * np.pi * f * q * (1 + .0007 * ((i * 7 + q) % 5 - 2)) * t + i * 1.7 + q) * g * (1 + .16 * np.sin(2 * np.pi * (.7 + .13 * i) * t + seed + i))
    return y / len(names) * .55


def whale_song(s, pts, seed):
    """鯨の声: 低い喉のうなりが、水の中を滑って上がり、裏返る"""
    t = T(s)
    f = np.interp(t, [p[0] for p in pts], [p[1] for p in pts]) * (1 + .018 * np.sin(2 * np.pi * 5.3 * t + seed) * np.clip(t / s * 2, 0, 1))
    a = np.interp(t, [p[0] for p in pts], [p[2] for p in pts])
    ph = 2 * np.pi * np.cumsum(f) / SR
    y = sum(np.sin(q * ph + q * .7) * g for q, g in ((1, 1), (2, .72), (3, .50), (4, .28), (5, .20), (6, .10)))
    grate = .72 + .28 * np.sin(2 * np.pi * np.cumsum(np.full(n(s), 31.)) / SR)
    return peak(peak(y * a * grate, 520, 2.2, 2.0), 1250, 2.6, 1.7) * .5


@sound('suiton.umiwari.call', ja='空が水の幕のように裂ける', en='The air tears open like wet silk', dist=60)
def _(k):
    s = 1.9
    t = T(s)
    tear = tvf(noise(s, 5000, .1), 700 + 2600 * np.clip(t / .32, 0, 1), 2400 + 5200 * np.clip(t / .32, 0, 1), slope=16, res=5) * env(s, (0, 0), (.13, .12), (.17, 1), (.34, .8), (.62, 0), (s, 0), curve=1.2) * (.55 + .45 * wobble(s, 46, .9, 5001)) * 1.2
    body = later(slap(s, 5002, 1.5, .8), .16) * 1.1
    run = later(tvf(noise(s, 5004, .4), 500, 900 + 2600 * T(s) / .8, slope=17, res=9) * env(s, (0, 0), (.06, 1), (.7, .35), (1.3, 0), (s, 0)), .26) * .75  # 光の筋が果てへ走る
    bell = suikin(s, 587, .8, .55, .24) + suikin(s, 880, .6, .42, .32) + suikin(s, 1175, .45, .30, .42) + suikin(s, 1568, .35, .22, .54)
    return drive(tear + body + run + bell, 1.6)


@sound('suiton.umiwari.rise', ja='海が二つに割れて立ち上がる', en='The sea parts and stands', dist=130)
def _(k):
    s = 4.4
    t = T(s)
    boom = sine(glide(s, 190, 66, .30)) * hit(s, .004, .5) * 1.1
    c = 330 + 2100 * np.clip(t / 1.1, 0, 1) ** 1.2 - 1300 * np.clip((t - 1.3) / 2.2, 0, 1)
    wall = tvf(noise(s, 5010, .55), c * .32, c * 1.6, slope=16, res=7) * env(s, (0, 0), (.08, .7), (1.0, 1), (2.0, .5), (s, 0), curve=1.3) * 1.7
    far = later(tvf(noise(s, 5011, .4), 420, 2900, slope=16, res=5) * env(s, (0, 0), (.3, 1), (1.0, .4), (2.2, 0), (s, 0)), .7) * .8
    reed = shou(s, ['E5', 'A5', 'B5', 'D6', 'E6', 'A4'], 1) * env(s, (0, 0), (.5, .15), (1.6, .9), (2.8, 1), (s, 0)) * .95
    return drive(boom + wall + far + reed + bubbles(s, np.interp(t, [0, 1, s], [60, 150, 20]), 5013, 300, 1800, (.01, .04)) * .55, 1.8)


@sound('suiton.umiwari.loop', ja='両側で海が低くうなる', en='Walls of sea murmur on both sides', loop=True, dist=60)
def _(k):
    s = 7.0
    t = T(s)
    sea = tvf(noise(s, 5020, .65), 170, 520 + 170 * np.sin(2 * np.pi * t / 3.5), slope=18, res=9) * wobble(s, 3, .35, 5021) * 1.1
    fall = bp(noise(s, 5022, .2), 1300, 4200) * wobble(s, 8, .6, 5023) * .22
    reed = shou(s, ['E5', 'A5', 'B5', 'E6'], 3) * (.5 + .5 * np.sin(2 * np.pi * t / 7 - 1.2)) * .26
    drops = sum(suikin(s, f, .4, .16, at) for f, at in ((880, .6), (1175, 2.1), (988, 3.8), (1319, 5.2)))
    return loop(drive(sea + fall + reed + drops + bubbles(s, 22, 5024, 300, 1200) * .5, 1.3), .8)


@sound('suiton.umiwari.kujira', ja='鯨が頭上で歌う', en='A whale sings overhead', dist=120)
def _(k):
    s = 4.0
    t = T(s)
    a = whale_song(s, [(0, 170, 0), (.25, 185, .8), (.9, 230, 1), (1.35, 420, .9), (1.6, 610, .7), (1.9, 560, .35), (2.1, 250, 0), (s, 240, 0)], 0)
    b = whale_song(s, [(0, 300, 0), (1.9, 300, 0), (2.1, 330, .7), (2.7, 290, .9), (3.3, 205, .5), (3.8, 180, 0), (s, 180, 0)], 2) * .8
    pour = tvf(noise(s, 5030, .3), 500, 2600, slope=16, res=5) * env(s, (0, 0), (.6, .1), (1.5, .8), (2.6, .7), (s, 0)) * .45       # 腹から落ちる水
    return drive(reverb(a + b, 1.6, wet=.4, tail=False)[:n(s)] * 1.2 + pour + bubbles(s, 34, 5031, 260, 1100, (.014, .05)) * .5, .8)


@sound('suiton.umiwari.te', ja='壁から水の手が伸びる', en='A hand of water lunges from the wall', var=3, dist=32)
def _(k):
    s = .75
    t = T(s)
    lunge = tvf(noise(s, 5040 + 5 * k, .4), 380 + 1200 * t / s, 900 + 2900 * np.exp(-((t - .10) / .09) ** 2), slope=18, res=9) * env(s, (0, 0), (.08, 1), (.17, .5), (s, 0), curve=1.4) * 1.4
    grip = later(slap(s, 5041 + 5 * k, .7, .9), .12) * .9
    gulp = later(sine(glide(s, 410 - 40 * k, 180, .07)) * hit(s, .003, .10), .13) * .8
    return drive(lunge + grip + gulp + bubbles(s, 55, 5043 + 5 * k, 380, 1500) * .55, 1.6)


@sound('suiton.umiwari.kashiwade', ja='海の底に柏手が一つ', en='A single clap on the sea floor', dist=70)
def _(k):
    s = 1.5
    t = T(s)
    clap = bp(noise(s, 5050, 0), 800, 4600) * hit(s, .0004, .016) * 2.2 + modes(s, [540, 910, 1480], [.045, .03, .02], [1, .7, .5], 5051) * .9
    echo = sum(later(bp(noise(s, 5052 + i, .1), 700 - 90 * i, 3200 - 500 * i) * hit(s, .002, .03), at) * g for i, (at, g) in enumerate(((.085, .34), (.17, .20), (.27, .11))))
    ring = suikin(s, 440, .55, .40, .01) + suikin(s, 660, .4, .22, .02)
    return drive(clap + echo + ring, 1.5)


@sound('suiton.umiwari.close', ja='海が閉じて来る', en='The sea comes shut', dist=140)
def _(k):
    s = 2.0
    t = T(s)
    c = 420 + 3000 * np.clip(t / .60, 0, 1) ** 1.8 - 1900 * np.clip((t - .65) / 1.0, 0, 1)
    rush = tvf(noise(s, 5060, .5), c * .30, c * 1.6, slope=16, res=7) * env(s, (0, .1), (.55, 1), (.75, .8), (1.3, .25), (s, 0), curve=1.1) * 1.8
    pound = sum(later(sine(glide(s, 260, 110, .05)) * hit(s, .001, .13), .06 * i + .02) * (.25 + .10 * i) for i in range(9))     # 果てから順にぶつかる
    return drive(rush + pound + sine(glide(s, 90, 230, .5)) * env(s, (0, 0), (.5, .7), (.8, 0), (s, 0)) * .7, 1.8)


@sound('suiton.umiwari.gekitotsu', ja='二つの海がぶつかる', en='Two seas collide', dist=170)
def _(k):
    s = 4.8
    t = T(s)
    crack = bp(noise(s, 5070, 0), 1000, 6000) * hit(s, .0006, .055) * 1.8
    boom = sine(glide(s, 240, 54, .15)) * hit(s, .0015, .55) * 1.2 + sine(glide(s, 480, 190, .08)) * hit(s, .001, .16) * .8
    c = 1000 + 3000 * np.exp(-((t - .22) / .4) ** 2)
    up = tvf(noise(s, 5071, .5), c * .27, c * 1.7, slope=15, res=6) * env(s, (0, 0), (.03, 1), (.8, .85), (1.9, .25), (s, 0), curve=1.4) * 1.8
    second = later(slap(s, 5073, 2.4, .9), .30) * 1.0 + later(slap(s, 5075, 2.6, .7), .62) * .7
    rain = later(bp(noise(s, 5077, 0), 1700, 6200) * env(s, (0, 0), (.8, .5), (2.0, .35), (s, 0)), .9) * .32
    return drive(crack + boom + up + second + rain + bubbles(s, np.interp(t, [0, .9, 2, s], [70, 150, 110, 14]), 5078, 520, 2800, (.005, .025)) * .8, 2.0)


@sound('suiton.umiwari.ame', ja='海が雨になって降る', en='The sea falls as rain', dist=60)
def _(k):
    s = 4.4
    t = T(s)
    e = env(s, (0, 0), (.5, 1), (2.4, .7), (s, 0))
    rain = bp(noise(s, 5080, .1), 1500, 6000) * e * wobble(s, 13, .3, 5081) * .55 + tvf(noise(s, 5082, .5), 300, 1100, slope=18, res=4) * e * .4
    reed = shou(s, ['A5', 'B5', 'E6', 'A4'], 5) * env(s, (0, 0), (1.0, .9), (2.6, .7), (s, 0)) * .55
    drops = sum(suikin(s, f, .5, .20, at) for f, at in ((1175, .9), (880, 1.6), (1319, 2.2), (988, 2.9), (1175, 3.4)))
    return drive(rain + reed + drops + bubbles(s, np.interp(t, [0, 1, s], [20, 90, 12]), 5083, 700, 2800, (.005, .02)) * .8, 1.3)


@sound('suiton.umiwari.uo', ja='落ちてきた鯛が跳ねる', en='A fallen sea bream flops', var=3, dist=24)
def _(k):
    s = .42
    wet = bp(noise(s, 5090 + 4 * k, .2), 500, 3600) * hit(s, .0006, .022) * 1.7
    flap = sum(later(bp(noise(s, 5091 + 4 * k + i, .2), 700, 3000) * hit(s, .001, .012), .07 + (.048 - .004 * k) * i) * (.7 - .12 * i) for i in range(4))
    thud = sine(glide(s, 330 - 30 * k, 170, .03)) * hit(s, .001, .05) * 1.1
    return drive(wet + flap + thud + bubbles(s, 40, 5095 + k, 700, 2200) * .4, 1.5)


# ---------------------------------------------------------------- 白糸千条

def ito_note(s, f, seed, bow=0.0):
    """濡れた細い糸の鳴り: 琴より細く、立ち上がりに水の粒が付く"""
    x = pluck(f, s, .9972, .72, .06, seed)
    return (x * (1 + bow * np.sin(2 * np.pi * 6 * T(s) + seed)) + bp(noise(s, seed + 1, 0), 2400, 6800) * hit(s, .0003, .004) * .35)[:n(s)]


@sound('suiton.shiraito.haru', ja='水の糸が音もなく張られる', en='Threads of water are strung', dist=44)
def _(k):
    s = 2.4
    t = T(s)
    r = rng(5100)
    hiss = tvf(noise(s, 5101, 0), 1500 + 2600 * np.clip(t / .3, 0, 1), 4200 + 3600 * np.clip(t / .3, 0, 1), slope=17, res=6) * env(s, (0, 0), (.05, .8), (.32, .5), (.7, 0), (s, 0)) * .55 * (.4 + .6 * wobble(s, 60, .9, 5102))
    zing = sum(later(ito_note(s, f, 5110 + i), .03 + .035 * i + r.uniform(0, .02)) * (.55 - .03 * i) for i, f in enumerate((587, 880, 698, 1175, 932, 1397, 784, 1568, 1047, 1760)))
    breath = shou(s, ['D5', 'A5', 'E6'], 9) * env(s, (0, 0), (.4, .2), (1.2, .7), (s, 0)) * .45
    return drive(hiss + zing + breath + slap(s, 5120, .4, .6) * .5, 1.4)


@sound('suiton.shiraito.shizuku', ja='雫が糸を伝う', en='A drop slides along a thread', dist=36)
def _(k):
    s = 1.5
    t = T(s)
    f = 520 * 2 ** (np.clip(t / .74, 0, 1) ** 1.6 * 1.25)
    slide = np.sin(2 * np.pi * np.cumsum(f * (1 + .01 * np.sin(2 * np.pi * 13 * t))) / SR) * env(s, (0, 0), (.10, .35), (.62, .6), (.75, 0), (s, 0)) * .5
    silk = bp(noise(s, 5130, .1), 1600, 4200) * env(s, (0, 0), (.1, .4), (.7, .8), (.76, 0), (s, 0)) * wobble(s, 28, .7, 5131) * .20
    plink = suikin(s, 1175, .42, .75, .76) + later(sine(glide(s, 620, 1500, .02)) * hit(s, .001, .035), .755) * .8
    return drive(slide + silk + plink, 1.3)


@sound('suiton.shiraito.hiku', ja='千の糸がいっせいに引かれる', en='A thousand threads pull tight', dist=90)
def _(k):
    s = 2.4
    t = T(s)
    r = rng(5140)
    snap = bp(noise(s, 5141, 0), 1100, 6500) * hit(s, .0004, .02) * 1.7 + modes(s, [310, 742, 1190, 1920], [.10, .07, .05, .03], [1, .8, .6, .4], 5142) * 1.0
    wires = sum(later(ito_note(s, f, 5150 + i, .2), .004 * i) * .42 for i, f in enumerate((294, 392, 440, 587, 659, 880, 988, 1175, 1319, 1760, 1976, 2349)))
    rip = grains(s, 150, 5160, 1500, 6500, (.002, .009), (.3, 1), 7)[:n(s)] * env(s, (0, 0), (.02, 1), (.34, .5), (.62, 0), (s, 0)) * .9            # 白い線が走る
    shift = later(tvf(noise(s, 5161, .6), 200, 900, slope=18, res=8) * env(s, (0, 0), (.05, 1), (.35, .4), (.7, 0), (s, 0)), .10) * 1.1      # 景色が滑る
    thud = sine(glide(s, 230, 92, .07)) * hit(s, .001, .16) * .9
    return drive(snap + wires + rip + shift + thud, 1.8)


@sound('suiton.shiraito.kire', ja='水の糸が斬る', en='A water thread cuts', var=3, dist=28)
def _(k):
    s = .34
    t = T(s)
    thin = tvf(noise(s, 5170 + 4 * k, .1), 1500, 4800 - 7000 * t, slope=18, res=10) * env(s, (0, 0), (.006, 1), (.07, .35), (s, 0), curve=1.6) * 1.2
    ring = ito_note(s, (988, 1175, 880)[k % 3], 5171 + 4 * k) * .8
    wet = bp(noise(s, 5172 + 4 * k, .3), 380, 1500) * hit(s, .002, .040) * 2.0
    return drive(thin + ring + wet, 1.4)


@sound('suiton.shiraito.taki', ja='糸が水に戻って落ちる', en='The threads fall as plain water', dist=44)
def _(k):
    s = 2.2
    t = T(s)
    sheet = tvf(noise(s, 5180, .4), 420, 1500 + 1600 * np.exp(-((t - .35) / .3) ** 2), slope=17, res=5) * env(s, (0, 0), (.12, .4), (.40, 1), (.9, .35), (s, 0), curve=1.3) * 1.2
    patter = bubbles(s, np.interp(t, [0, .3, .9, s], [10, 150, 60, 4]), 5181, 620, 2700, (.005, .022)) * 1.0
    last = suikin(s, 880, .5, .25, 1.15) + suikin(s, 587, .5, .20, 1.45)
    return drive(sheet + patter + last, 1.4)


# ---------------------------------------------------------------- 海月の衣

def glass(s, f, seed, tau=.6):
    """濡れた硝子の縁をこする音: ゆっくり満ちて、わずかに揺れる"""
    t = T(s)
    v = 1 + .004 * np.sin(2 * np.pi * 4.3 * t + seed)
    return sum(np.sin(2 * np.pi * np.cumsum(f * q * v) / SR + seed * q) * g for q, g in ((1, 1), (2.01, .34), (3.04, .16), (4.9, .06)))


@sound('suiton.kurage.on', ja='大きな海月が傘をひらく', en='A great jellyfish opens its bell', dist=32)
def _(k):
    s = 2.0
    t = T(s)
    rise = bubbles(s, np.interp(t, [0, .1, .5, s], [40, 110, 40, 4]), 5200, 300, 1500, (.012, .045)) * .8
    swell_ = tvf(noise(s, 5201, .5), 200, 380 + 1300 * np.exp(-((t - .5) / .22) ** 2), slope=18, res=10) * env(s, (0, 0), (.2, .3), (.5, 1), (.85, .25), (s, 0)) * 1.4
    puff = later(sine(glide(s, 210, 430, .09)) * hit(s, .02, .16), .42) * .8
    halo = (glass(s, 523, 1) + .8 * glass(s, 784, 2) + .5 * glass(s, 1175, 3)) * env(s, (0, 0), (.45, .1), (.8, .8), (s, 0), curve=1.4) * .22
    return drive(rise + swell_ + puff + halo, 1.4)


@sound('suiton.kurage.loop', ja='海月がゆっくり息をする', en='The jellyfish breathes slowly', loop=True, dist=16, vol=.7)
def _(k):
    s = 6.6
    t = T(s)
    b = (t / 2.2) % 1
    push = np.exp(-((b - .16) / .10) ** 2)
    water = tvf(noise(s, 5210, .6), 190, 380 + 620 * push, slope=20, res=9) * (.22 + .78 * push) * 1.0
    halo = sum(glass(s, f, i) * (.5 + .5 * np.sin(2 * np.pi * t / 6.6 * (i + 1) + i * 2)) for i, f in enumerate((392, 587, 880))) * .10
    beads = sum(suikin(s, f, .25, .10, at) for f, at in ((1175, .4), (1319, 1.5), (988, 2.7), (1568, 3.9), (1175, 5.1)))
    return loop(drive(water + halo + beads + bubbles(s, 7, 5211, 500, 1500) * .5, 1.2), .7)


@sound('suiton.kurage.sasu', ja='触手が刺す', en='Tentacles sting', var=3, dist=24)
def _(k):
    s = .8
    lash = tvf(noise(s, 5220 + 4 * k, .2), 700, 3600 - 3200 * T(s), slope=17, res=10) * env(s, (0, 0), (.03, 1), (.12, .3), (s, 0), curve=1.5) * 1.0
    prick = sum(later(modes(s, [1480 + 170 * i + 60 * k, 2630 + 190 * i], [.030, .016], [1, .5], 5221 + i) * .8, .07 + .035 * i) for i in range(5))
    numb = later(sine(330 + 24 * np.sin(2 * np.pi * 27 * T(s))) * hit(s, .02, .16), .09) * .8
    return drive(lash + prick + numb + bubbles(s, 30, 5223 + k, 500, 1700) * .4, 1.5)


@sound('suiton.kurage.fuwa', ja='海月の傘が打撃を受け流す', en='The bell cushions a blow', var=3, dist=24)
def _(k):
    s = .7
    boing = sine(glide(s, 520 - 40 * k, 205, .06) * (1 + .05 * np.sin(2 * np.pi * 11 * T(s)) * np.exp(-T(s) / .2))) * hit(s, .003, .15) * 1.2
    wet = tvf(noise(s, 5230 + 4 * k, .5), 240, 700 + 1700 * np.exp(-T(s) / .06), slope=18, res=8) * hit(s, .004, .09) * 1.3
    return drive(boing + wet + bubbles(s, np.interp(T(s), [0, .15, s], [60, 50, 3]), 5231 + k, 420, 1700) * .6, 1.4)


@sound('suiton.kurage.off', ja='海月が泳ぎ去る', en='The jellyfish drifts away', dist=28)
def _(k):
    s = 1.6
    t = T(s)
    squeeze = tvf(noise(s, 5240, .5), 230, 500 + 1500 * np.exp(-((t - .12) / .10) ** 2), slope=18, res=9) * env(s, (0, 0), (.09, 1), (.35, .35), (1.0, 0), (s, 0)) * 1.4
    up = (glass(s, 587, 1) * .7 + glass(s, 880, 2) * .5) * env(s, (0, .1), (.15, .7), (s, 0)) * .30 * (1 + 0 * t)
    trail = bubbles(s, np.interp(t, [0, .2, 1.0, s], [30, 100, 30, 2]), 5241, 600, 2400, (.007, .026)) * .8
    return drive(squeeze + up + trail, 1.4)


# ---------------------------------------------------------------- 大水車

def giii(s, f0, f1, seed, peakat=.6):
    """濡れた木の軸が軋む: 引っ掛かっては滑る細かい刻みが、木の胴を鳴らす。溜まるほど高く詰まる"""
    t, r = T(s), rng(seed)
    f = np.interp(t, [0, s * peakat, s], [f0, f1, f1 * .82]) * (1 + .05 * wobble(s, 23, 1, seed + 1))
    ph = np.cumsum(f) / SR
    i = np.nonzero(np.diff(np.floor(ph)) > 0)[0]
    x = np.zeros(len(t))
    x[i] = r.uniform(.45, 1, len(i))
    x = fftc(x, noise(.012, seed + 2, .2) * np.exp(-T(.012) / .0025))
    y = sum(bp(x, q * .93, q * 1.07) * g for q, g in ((410, 1.0), (735, .95), (1190, .7), (1940, .42), (3100, .18)))
    return y / (np.abs(y).max() + 1e-9) * env(s, (0, 0), (.10 * s, .55), (peakat * s, 1), (.86 * s, .45), (s, 0))


def fftc(a, b):
    m = len(a) + len(b)
    return np.fft.irfft(np.fft.rfft(a, m) * np.fft.rfft(b, m), m)[:len(a)]


def goton(s, seed, big=1.0):
    """太い軸が受けに落ちる: 腹に来る一打と、箱の胴のこもり"""
    return (sine(glide(s, 150 * big, 62 * big, .035)) * hit(s, .002, .13) * 1.5
            + modes(s, [186 * big, 292 * big, 455 * big, 720 * big, 1130], [.10, .075, .05, .03, .014], [1, .8, .6, .4, .25], seed) * .9
            + bp(noise(s, seed + 1, .4), 300, 2400) * hit(s, .001, .010) * .9)


@sound('suiton.suisha.deru', ja='水車が組み上がる', en='A waterwheel assembles itself', dist=40)
def _(k):
    s = 1.7
    t = T(s)
    rise = tvf(noise(s, 5300, .6), 150, 300 + 2600 * np.clip(t / .55, 0, 1) ** 2 * np.exp(-np.clip(t - .55, 0, None) / .16), slope=18, res=9) * env(s, (0, 0), (.08, .4), (.52, 1), (.95, .3), (s, 0)) * 1.5
    # 板が一枚ずつ嵌まっていく。最後の一枚だけ重い
    ita = sum(later(modes(s, [540 + 41 * (i * 5 % 7), 910 + 63 * (i * 3 % 5), 1660], [.030, .020, .010], [1, .7, .4], 5310 + i) * (.35 + .05 * i), .10 + .046 * i) for i in range(11))
    return drive(rise + ita * .9 + later(goton(s, 5330, .92), .64) * 1.1 + bubbles(s, np.interp(t, [0, .2, .9, s], [30, 120, 40, 4]), 5340, 360, 1700) * .6, 1.5)


@sound('suiton.suisha.mawaru', ja='水車が軋んで回る', en='The waterwheel creaks and turns', var=4, dist=40)
def _(k):
    s = 1.35
    t = T(s)
    gi = np.zeros(n(s))
    g = giii(.46, 34 + 4 * k, 92 + 9 * k, 5350 + 7 * k)
    gi[:len(g)] = g
    # ギィ…ゴトン。落ちた拍子に、桶の水がざぶりと零れる
    zabu = later(tvf(noise(s, 5360 + k, .6), 180, 420 + 2200 * np.exp(-((t - .10) / .10) ** 2), slope=18, res=8) * env(s, (0, 0), (.05, .9), (.16, 1), (.5, .3), (.85, 0), (s, 0)), .43) * 1.0
    return drive(gi * .85 + later(goton(s, 5370 + 5 * k, 1 + .05 * (k % 2)), .44) * 1.15 + zabu + bubbles(s, np.interp(t, [0, .4, .7, s], [10, 30, 70, 6]), 5380 + k, 380, 1800) * .45, 1.45)


@sound('suiton.suisha.sukuu', ja='桶が敵をすくう', en='A bucket scoops someone up', var=3, dist=32)
def _(k):
    s = .95
    t = T(s)
    up = tvf(noise(s, 5390 + 5 * k, .5), 200, 500 + 2900 * np.clip(t / .3, 0, 1) ** 1.5 * np.exp(-np.clip(t - .3, 0, None) / .10), slope=17, res=9) * env(s, (0, 0), (.02, .8), (.28, 1), (.5, .3), (s, 0)) * 1.2
    kon = modes(s, [330 - 18 * k, 520, 860], [.07, .045, .02], [1, .7, .4], 5392 + k) * .9
    return drive(slap(s, 5393 + 5 * k, .7, .6) * .6 + up + kon + later(bubbles(s, np.interp(t, [0, .3, s], [90, 60, 4]), 5396 + k, 420, 2000), .06) * .7, 1.5)


@sound('suiton.suisha.otosu', ja='水ごと落とされる', en='Dropped with a bucketful of water', var=3, dist=36)
def _(k):
    s = 1.3
    t = T(s)
    don = sine(glide(s, 130 - 8 * k, 46, .05)) * hit(s, .002, .15) * 1.5
    rain = bubbles(s, np.interp(t, [0, .06, .3, s], [10, 140, 50, 4]), 5410 + k, 520, 2500, (.006, .024)) * .8
    wash = later(tvf(noise(s, 5413 + k, .5), 260, 700 + 3600 * np.exp(-t / .16), slope=16, res=6) * hit(s, .02, .24), .04) * .8
    return drive(don + slap(s, 5416 + 5 * k, 1.5) * 1.1 + rain + wash, 1.6)


@sound('suiton.suisha.kuzure', ja='水車が水に還る', en='The waterwheel returns to water', dist=40)
def _(k):
    s = 2.4
    t = T(s)
    g = np.zeros(n(s))
    e = giii(.5, 96, 30, 5420, .25)
    g[:len(e)] = e
    ita = sum(later(modes(s, [420 - 14 * i, 700 + 23 * i, 1280], [.040, .025, .010], [1, .7, .3], 5430 + i) * (.55 - .04 * i), .22 + .05 * i + .004 * i * i) for i in range(9))
    fall = later(tvf(noise(s, 5440, .6), 110, 380 + 3400 * np.exp(-((t - .16) / .22) ** 2), slope=16, res=7) * env(s, (0, 0), (.12, 1), (.45, .7), (1.5, .08), (s, 0)), .42) * 1.6
    don = later(sine(glide(s, 96, 38, .09)) * hit(s, .004, .26), .50) * 1.3
    return drive(g * .7 + ita * .8 + fall + don + later(bubbles(s, np.interp(t, [0, .2, 1.0, s], [30, 160, 40, 2]), 5450, 340, 2200), .40) * .8, 1.5)
