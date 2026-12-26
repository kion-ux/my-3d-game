"""装備の音。布を被く・鎖を着る・札の具足を着ける・陣羽織を翻す。札は小さな鉄板が緒で繋がった鳴り、鎖は細かな輪の流れ"""
from dsp import *
from nksound import sound
from parts import *
from buki import kusari


def flap(s, seed, at, lo=260, hi=2400, tau=.045):
    """布が一度、空気を打つ"""
    x = T(s) - at
    e = np.where(x > 0, np.exp(-np.maximum(x, 0) / tau) * np.clip(x / .006, 0, 1), 0)
    return tvf(noise(s, seed, .4), lo, 500 + hi * e) * e


def rustle(s, seed, up=.4, lo=700, hi=3400, grit=.4):
    """布の擦れ。織り目の粗さが細かく揺れる"""
    e = swell(s, up, 1.3, 1.7)
    return tvf(noise(s, seed, .3), lo, lo + (hi - lo) * e) * e * (1 - grit + grit * wobble(s, 55, 1, seed + 1))


def plates(s, rate, seed, base=1150, tau=.030):
    """札の束が触れ合う。低めの鉄の短い鳴りを、ばらばらに散らす"""
    r = np.random.default_rng(seed)
    out = np.zeros(n(s))
    at = .012
    while at < s - .05:
        k = float(np.interp(at / s, np.linspace(0, 1, len(rate)), rate))
        f = base * r.uniform(.62, 1.7)
        m = .18
        one = modes(m, [f, f * 1.52, f * 2.31, f * 3.07], [tau * r.uniform(.6, 1.5), tau * .8, tau * .5, tau * .3], [1, .6, .4, .22], seed=int(at * 1e5) + seed)
        one += tvf(noise(m, int(at * 9e4) + seed, .3), 500, 2600) * hit(m, .0008, .010) * .9
        i = n(at)
        j = min(len(out), i + len(one))
        out[i:j] += one[:j - i] * r.uniform(.25, 1)
        at += r.exponential(1 / max(k, .5))
    return out


@sound('soubi.kiru.nuno', ja='布をまとう', en='Cloth is pulled on', var=3, vol=.8, dist=12)
def _(k):
    s = .55
    return reverb(drive(rustle(s, 9500 + 9 * k, .32, 1100, 4200) * 2.2 + flap(s, 9503 + k, .23, 240, 1900, .040) * 1.6 + mix(s, (thump(.14, 210, 120, .03, .03) * .5, .30, .7)), 1.4), .25, .08, hi=4200)


@sound('soubi.kiru.kusari', ja='鎖帷子を着込む', en='Chain mail is donned', var=3, vol=.5, dist=14)
def _(k):
    s = .7
    fall = kusari(s, 9520 + k, env(s, (0, 40), (.10, 170), (.34, 120), (.52, 26), (s, 3)), .036, 1900)
    return reverb(drive(fall * .8 + rustle(s, 9523 + k, .3, 420, 1900) * .8 + mix(s, (smack(.2, 9526 + k, 260, 1700, .018), .36, .55)), 1.4), .3, .10, hi=6000)


@sound('soubi.kiru.yoroi', ja='具足を着ける', en='Lamellar armour is laced on', var=3, vol=.9, dist=16)
def _(k):
    s = .8
    cord = mix(s, (rustle(.2, 9540 + k, .7, 900, 3000, .7), .44, .8), (smack(.12, 9543 + k, 500, 2600, .010), .60, .5))
    return reverb(drive(plates(s, (34, 46, 14, 18, 3), 9546 + 7 * k) * .55 + mix(s, (thump(.3, 190, 92, .04, .06), .05, .55), (thump(.2, 230, 120, .03, .04), .27, .4)) + cord, 1.5), .35, .12, hi=5200)


@sound('soubi.kiru.jinbaori', ja='陣羽織を翻して着る', en='War coat is swept on', var=2, vol=.95, dist=16)
def _(k):
    s = .9
    air = whoosh(.6, 9560 + 9 * k, 210, 1500, .5, .9, .3)
    return reverb(drive(mix(s, (air, 0, .9), (plates(.5, (26, 14, 3), 9563 + k), .30, .38)) + flap(s, 9566 + k, .31, 220, 2400, .06) * 1.8 + flap(s, 9569 + k, .47, 260, 1700, .04) * .8, 1.5), .45, .14, hi=5200)


@sound('soubi.kusari_hajiku', ja='鎖が刃を滑らせる', en='Mail turns a blade', var=3, vol=.95, dist=24)
def _(k):
    s = .6
    slide = tvf(noise(s, 9580 + k, .1), 1500, 1500 + 2600 * np.exp(-T(s) / .09)) * hit(s, .001, .07) * .8
    return reverb(drive(metal(s, 1450 + 130 * k, 9583 + k, .14, 1.0) * .5 + slide + kusari(s, 9586 + k, 190 * np.exp(-T(s) / .12), .035, 2100) * .6 + mix(s, (thump(.2, 420, 200, .02, .035), 0, .5)), 1.6), .4, .12, hi=6500)


@sound('soubi.doumaru_uke', ja='札の鎧が受け止める', en='Lamellar takes the blow', var=3, vol=.95, dist=22)
def _(k):
    s = .5
    return reverb(drive(mix(s, (thump(.3, 330, 130, .025, .06), 0, .9)) + modes(s, [620 + 40 * k, 985, 1460, 2210], [.06, .045, .03, .02], [1, .7, .5, .3], seed=9600 + k) * .6
                        + tvf(noise(s, 9603 + k, .3), 380, 2300) * hit(s, .0008, .018) * 1.1 + plates(s, (60, 20, 4, 1), 9606 + k, 1250, .022) * .45, 1.8), .3, .10, hi=5000)


@sound('soubi.doumaru_chakuchi', ja='具足が重く着地する', en='Heavy armour lands', var=2, vol=.95, dist=22)
def _(k):
    s = .7
    return reverb(drive(mix(s, (thump(.4, 260, 85, .035, .09), 0, 1.0)) + tvf(noise(s, 9620 + k, .6), 180, 1100) * hit(s, .002, .06) * 1.1 + plates(s, (90, 34, 8, 2), 9623 + k, 980, .032) * .6, 1.8), .4, .12, hi=4200)
