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


# ---- 面と笠 -----------------------------------------------------------------
@sound('soubi.kiru.men', ja='面を着ける', en='Mask is tied on', var=2, vol=.8, dist=12)
def _(k):
    s = .6
    tok = wood(.2, 520 + 60 * k, 9640 + k, .045) + mix(.2, (thump(.15, 260, 150, .02, .03), 0, .4))
    return reverb(drive(mix(s, (tok, .02, 1.1), (rustle(.24, 9643 + k, .6, 1200, 3400, .8), .20, .9), (smack(.1, 9646 + k, 700, 2800, .008), .40, .45)), 1.4), .3, .10, hi=4600)


@sound('soubi.kiru.kasa', ja='笠を被る', en='Straw hat is put on', var=2, vol=.7, dist=12)
def _(k):
    s = .6
    dry = grains(s, 620 * swell(s, .35, 1.2, 1.6), 9660 + k, 900, 3800, (.001, .007), (.15, .9))
    return reverb(drive(dry * 1.1 + rustle(s, 9663 + k, .35, 600, 2600, .7) * 1.3 + mix(s, (thump(.14, 230, 130, .03, .03), .26, .5)), 1.4), .25, .08, hi=4600)


@sound('soubi.men_ageru', ja='面をずらす', en='Mask slides aside', var=3, vol=.8, dist=10)
def _(k):
    s = .4
    return reverb(drive(rustle(s, 9680 + k, .3, 900, 2800, .8) * 1.1 + mix(s, (wood(.16, 640 + 70 * k, 9683 + k, .035), .17, .9), (wood(.12, 820 + 60 * k, 9686 + k, .02), .23, .4)), 1.3), .25, .08, hi=4600)


@sound('soubi.hachigane_hajiku', ja='鉢金が矢を弾く', en='Brow plate turns a shot', var=3, vol=.95, dist=22)
def _(k):
    s = .6
    return reverb(drive(metal(s, 1180 + 90 * k, 9700 + k, .16, 1.1) * .7 + tvf(noise(s, 9703 + k), 1400, 4200) * hit(s, .0006, .014) * 1.0 + mix(s, (thump(.18, 460, 210, .015, .03), 0, .7)), 1.6), .4, .12, hi=6500)


@sound('soubi.hyottoko_fuku', ja='火を吹き消す', en='Flames are blown out', var=2, vol=.9, dist=16)
def _(k):
    s = .6
    e = env(s, (0, 0), (.03, 1), (.22, .8), (.42, .1), (s, 0))
    return reverb(drive(tvf(noise(s, 9720 + k, .3), 480, 1500 + 900 * e) * e * 1.7 + sine(glide(s, 420, 300, .2)) * e * .12 + grains(s, 260 * e, 9723 + k, 900, 3000, (.001, .006), (.1, .6)) * .5, 1.4), .3, .10, hi=4200)


@sound('soubi.karasu_naku', ja='烏が背後を告げる', en='Crow warns of your back', var=2, vol=.95, dist=20)
def _(k):
    s = .95

    def caw(m, f, seed):
        x = T(m)
        fr = f * (1 + .10 * np.sin(np.pi * np.clip(x / m, 0, 1))) * (1 - .16 * x / m) * (1 + .02 * wobble(m, 60, 1, seed))
        raw = saw(fr, m, seed) * (.62 + .38 * np.sign(np.sin(2 * np.pi * 74 * x))) + noise(m, seed + 1, .2) * .35
        v = bp(raw, 750, 1250) * 1.2 + bp(raw, 1500, 2300) * 1.0 + bp(raw, 2700, 3600) * .35
        return v * env(m, (0, 0), (.02, 1), (m * .6, .85), (m, 0))
    return reverb(drive(mix(s, (caw(.30, 470 - 20 * k, 9740 + k), 0, 1.0), (caw(.38, 440 - 20 * k, 9745 + k), .40, .85)), 1.6), .5, .16, hi=5200)


# ---------------------------------------------------------------- 属性の羽織。布がひと煽りし、系統の声が短く重なる
def aori(s, seed):
    return flap(s, seed, .012, 240, 2100, .060) * 1.3 + rustle(s, seed + 2, .22, 600, 3000) * .55


@sound('soubi.haori_homura', ja='羽織の柄が燃え立つ', en='Haori weave flares', var=2, vol=.9, dist=18)
def _(k):
    s = .9
    fire = tvf(noise(s, 9800 + k, .4), 180, 300 + 1300 * swell(s, .22, 1.2, 2.2)) * swell(s, .20, 1.1, 2.0) * (1 - .35 * wobble(s, 17, 1, 9803 + k))
    return reverb(drive(aori(s, 9805 + k) + fire * 2.4 + grains(s, 34, 9808 + k, 1500, 4200) * .7, 1.5), .4, .12, hi=5200)


@sound('soubi.haori_mio', ja='羽織の柄に水が走る', en='Water runs through the haori', var=2, vol=.8, dist=18)
def _(k):
    s = .95
    r = np.random.default_rng(9820 + k)
    out = aori(s, 9822 + k)
    for i in range(7):
        m, f = .22, r.uniform(360, 880)
        t = T(m)
        drop = np.sin(2 * np.pi * np.cumsum(f * (1 + .55 * np.clip(t / .06, 0, 1))) / SR) * np.exp(-t / .045) * np.clip(t / .003, 0, 1)
        out = out + mix(s, (drop, .05 + i * .085 + r.uniform(0, .03), .62 - .05 * i))
    run = tvf(noise(s, 9826 + k, .2), 900, 1500 + 2200 * swell(s, .3, 1.2, 1.8)) * swell(s, .3, 1.2, 1.8) * (.6 + .4 * wobble(s, 24, 1, 9829))
    return reverb(drive(out + run * .9, 1.3), .5, .18, hi=5600)


@sound('soubi.haori_hayate', ja='羽織が風をはらむ', en='Wind fills the haori', var=2, vol=.95, dist=18)
def _(k):
    s = 1.0
    e = swell(s, .34, 1.4, 1.9)
    gust = tvf(noise(s, 9840 + k, .5), 220 + 200 * e, 420 + 1500 * e) * e
    thin = tvf(noise(s, 9843 + k, .1), 1700 + 900 * e, 2300 + 2000 * e) * swell(s, .42, 1.8, 1.6)
    return reverb(drive(aori(s, 9846 + k) * 1.1 + gust * 2.3 + thin * .8, 1.3), .45, .14, hi=5600)


@sound('soubi.haori_ikazuchi', ja='羽織の柄に稲妻が走る', en='Lightning crackles along the haori', var=2, vol=.8, dist=20)
def _(k):
    s = .8
    r = np.random.default_rng(9860 + k)
    out = aori(s, 9862 + k)
    for i, at in enumerate((.0, .07, .12, .22, .30, .41)):
        m = .12
        zap = tvf(noise(m, 9870 + i + 9 * k, .1), 900, 4200) * hit(m, .0006, r.uniform(.008, .022)) + tvf(noise(m, 9880 + i + 9 * k, .5), 240, 900) * hit(m, .0008, .016)
        out = out + mix(s, (zap, at, 1.5 * (1 - .11 * i)))
    t = T(s)
    hum = np.sign(np.sin(2 * np.pi * 232 * t)) * swell(s, .15, 1, 2.4) * (wobble(s, 60, 1, 9890) > .45)
    return reverb(drive(out + tvf(hum, 200, 1300) * .35, 1.5), .35, .10, hi=6000)


@sound('soubi.haori_iwao', ja='羽織の柄が地を鳴らす', en='Haori weave rumbles like stone', var=2, vol=.95, dist=18)
def _(k):
    s = .95
    r = np.random.default_rng(9900 + k)
    out = aori(s, 9902 + k) + mix(s, (thump(.4, 260, 118, .05, .10), .01, .9))
    for i, at in enumerate((.10, .19, .25, .36, .47)):
        m, f = .16, r.uniform(430, 900)
        clack = modes(m, [f, f * 1.71, f * 2.63], [.022, .014, .008], [1, .7, .45], seed=9910 + i + 7 * k) + tvf(noise(m, 9920 + i + 7 * k, .3), 700, 3200) * hit(m, .0006, .006)
        out = out + mix(s, (clack, at, .9 - .12 * i))
    grit = tvf(noise(s, 9930 + k, .4), 300, 2300) * swell(s, .3, 1.2, 2) * wobble(s, 38, 1, 9933)
    return reverb(drive(out + grit * .9, 1.4), .4, .12, hi=4600)


# ---------------------------------------------------------------- 銘のある得物の技
@sound('soubi.mei_okibi', ja='埋み火が熾きあがる', en='Sleeping coals burst into flame', var=2, vol=1.0, dist=32)
def _(k):
    s = 1.25
    t = T(s)
    # 息を吸う間 → 炎が一度に膨らむ → 炭のはぜる音が残る
    body = tvf(noise(s, 10000 + k, .5), 170, 260 + 2300 * np.exp(-np.maximum(t - .05, 0) / .20)) * np.clip(t / .035, 0, 1) * np.exp(-np.maximum(t - .06, 0) / .28)
    roar = tvf(noise(s, 10003 + k, .3), 380, 1700) * swell(s, .22, 1.2, 2.0) * (1 - .45 * wobble(s, 19, 1, 10005 + k))
    pop = np.zeros(n(s))
    r = np.random.default_rng(10010 + k)
    for i in range(11):
        m = .06
        pop = pop + mix(s, (tvf(noise(m, 10020 + i + 13 * k, .1), 700, r.uniform(2200, 4600)) * hit(m, .0005, r.uniform(.003, .009)), .16 + .9 * (i / 11) ** 1.2 + r.uniform(0, .03), 1.1 * (1 - i / 14)))
    return reverb(drive(body * 2.6 + roar * 1.5 + pop + mix(s, (thump(.4, 240, 96, .05, .11), .03, 1.0)), 1.7), .5, .14, hi=5200)


@sound('soubi.mei_wasurejio', ja='潮が寄せて返す', en='A tide surges and returns', var=2, vol=.95, dist=28)
def _(k):
    s = 1.15
    e = swell(s, .30, 1.3, 1.9)
    wash = tvf(noise(s, 10100 + k, .35), 260, 420 + 2700 * e) * e
    foam = tvf(noise(s, 10103 + k, .05), 1500, 4300) * swell(s, .55, 1.6, 1.8) * (.55 + .45 * wobble(s, 46, 1, 10105 + k))
    r = np.random.default_rng(10110 + k)
    # 刃が水を割るひと打ち → 潮が寄せる → 泡を残して引く
    slap = tvf(noise(.30, 10107 + k, .1), 520, 900 + 3000 * np.exp(-T(.30) / .05)) * hit(.30, .0015, .055)
    out = wash * 2.6 + foam * .9 + mix(s, (slap, 0, 3.4), (thump(.35, 300, 150, .06, .10), .01, .75))
    for i in range(8):
        m, f = .16, r.uniform(420, 1050)
        t = T(m)
        out = out + mix(s, (np.sin(2 * np.pi * np.cumsum(f * (1 + .5 * np.clip(t / .05, 0, 1))) / SR) * np.exp(-t / .032) * np.clip(t / .003, 0, 1), .30 + i * .085 + r.uniform(0, .04), .40))
    return reverb(drive(out, 1.4), .5, .16, hi=5600)


@sound('soubi.mei_nowaki', ja='つむじ風が立つ', en='A whirlwind rises', var=2, vol=1.0, dist=36)
def _(k):
    s = 2.1
    t = T(s)
    e = np.clip(t / .22, 0, 1) * np.clip((s - t) / .7, 0, 1)
    spin = .5 + .5 * np.sin(2 * np.pi * np.cumsum(5.2 + 1.6 * np.sin(t * 1.7 + k)) / SR)
    low = tvf(noise(s, 10200 + k, .5), 200, 420 + 520 * spin) * (.55 + .45 * spin)
    high = tvf(noise(s, 10203 + k, .15), 1300, 1900 + 1700 * spin) * (.25 + .75 * spin ** 2)
    leaf = grains(s, 26, 10208 + k, 1500, 3800)
    f = 520 + 170 * spin
    whistle = np.sin(2 * np.pi * np.cumsum(f) / SR) * .10 * spin
    return reverb(drive((low * 2.6 + high * 1.1 + leaf * .5 + whistle) * e, 1.4), .5, .16, hi=5400)


@sound('soubi.mei_yukiokoshi', ja='寒雷が落ちる', en='Winter lightning strikes', var=3, vol=1.0, dist=44)
def _(k):
    s = 1.3
    t = T(s)
    crack = tvf(noise(s, 10300 + k, .1), 600, 4600 - 2600 * np.clip(t / .25, 0, 1)) * np.exp(-t / .055) * np.clip(t / .0012, 0, 1)
    second = tvf(noise(s, 10304 + k, .1), 800, 3800) * np.where(t > .17, np.exp(-np.maximum(t - .17, 0) / .035), 0)
    roll = tvf(noise(s, 10308 + k, .5), 190, 820) * np.exp(-np.maximum(t - .05, 0) / .34) * np.clip(t / .03, 0, 1) * (.5 + .5 * wobble(s, 13, 1, 10311 + k))
    ring = modes(s, [1860, 2790, 3920], [.10, .07, .05], [1, .6, .35], seed=10320 + k) * .10
    return reverb(drive(crack * 3.0 + second * 1.5 + roll * 2.4 + ring + mix(s, (thump(.4, 260, 110, .04, .10), .0, .9)), 1.9), .7, .20, hi=6200)


@sound('soubi.mei_yamanemuri', ja='峰がせり上がる', en='Peaks thrust up', var=3, vol=1.0, dist=36)
def _(k):
    s = .95
    r = np.random.default_rng(10400 + k)
    t = T(s)
    out = mix(s, (thump(.5, 230, 88, .05, .13), .0, 1.3)) + tvf(noise(s, 10402 + k, .5), 230, 1100) * np.exp(-t / .16) * np.clip(t / .008, 0, 1) * 2.2
    for i in range(9):
        m, f = .16, r.uniform(380, 980)
        c = modes(m, [f, f * 1.63, f * 2.71], [.026, .016, .008], [1, .7, .4], seed=10410 + i + 11 * k) + tvf(noise(m, 10430 + i + 11 * k, .3), 800, 3600) * hit(m, .0006, .007)
        out = out + mix(s, (c, .02 + i * .062 + r.uniform(0, .03), 1.0 - .08 * i))
    grit = tvf(noise(s, 10450 + k, .3), 500, 3000) * swell(s, .25, 1.1, 2.2) * wobble(s, 42, 1, 10453)
    return reverb(drive(out + grit * 1.1, 1.6), .5, .13, hi=4800)
