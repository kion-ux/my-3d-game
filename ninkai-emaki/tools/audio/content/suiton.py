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
