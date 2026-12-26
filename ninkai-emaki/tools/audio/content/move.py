"""身のこなし"""
from dsp import *
from nksound import sound
from parts import *


@sound('move.air_jump', ja='宙を蹴る音', en='Air step', var=2, vol=.75)
def _(k):
    s = .42
    c = np.interp(T(s), [0, .05, .16, s], [500, 900, 2700, 1500])
    return tvf(noise(s, 2240 + k, .5), c * .6, c * 1.4, res=8) * hit(s, .004, .10) * 1.6 + thump(s, 240, 110, .03, .04) * .5


@sound('move.wall_jump', ja='壁を蹴る音', en='Wall kick', var=2, vol=.85)
def _(k):
    s = .42
    return drive(thump(s, 170, 62, .025, .05) + smack(s, 2260 + k, 350, 2800, .015) * .7 + whoosh(s, 2265 + k, 400, 2100, .25, .4, .3, 1, 2.4) * .8 + grains(s, 90 * np.exp(-T(s) / .1), 2270 + k, 500, 3200, (.001, .008)) * .4, 1.4)


@sound('move.charge_jump', ja='大きく跳ぶ音', en='Mighty leap', var=2, dist=24)
def _(k):
    s = .8
    return drive(thump(s, 120, 40, .06, .12) * 1.1 + whoosh(s, 2290 + 5 * k, 260, 2800, .22, 1, .4, 1, 2) * 1.2 + grains(s, 150 * np.exp(-T(s) / .15), 2295 + k, 280, 2400, (.002, .01)) * .45, 1.6)


@sound('move.vault', ja='飛び越える音', en='Vault', var=3, vol=.6)
def _(k):
    s = .30
    return whoosh(s, 2310 + 5 * k, 360, 1500 + 120 * k, .35, .4, .25) + smack(s, 2315 + k, 400, 2200, .010) * .5


@sound('move.land_roll', ja='受け身を取る音', en='Rolls to land', var=2, vol=.8)
def _(k):
    s = .55
    r = tvf(noise(s, 2340 + k, .5), 220, 2600) * wobble(s, 22, .85, 2345 + k) * swell(s, .3, 1, 1.8)
    return thump(s, 105, 52, .03, .05) * .7 + r * 1.2


@sound('move.land_hard', ja='重い着地音', en='Heavy landing', var=2, dist=24)
def _(k):
    s = .8
    return reverb(drive(thump(s, 125, 34, .045, .13, 3) * 1.2 + bp(noise(s, 2360 + k, .8), 110, 1600) * hit(s, .001, .06) * 1.6 + grains(s, 240 * np.exp(-T(s) / .12), 2365 + k, 260, 2600, (.002, .012)) * .6, 1.8), .5, .12, hi=2400)


@sound('move.splash', ja='水しぶき', en='Splash', var=3, vol=.8)
def _(k):
    s = .6
    r = rng(2380 + k)
    x = tvf(noise(s, 2385 + k, .4), 380, 900 + 4800 * np.exp(-T(s) / .08)) * hit(s, .004, .11) * 1.3
    for i in range(7):
        x = x + drop(s, r.uniform(420, 900), r.uniform(1100, 2300), r.uniform(.03, .36), r.uniform(.010, .026)) * r.uniform(.08, .26)
    return x


def _sub(k):
    s = .85
    pop = drive(sine(glide(s, 330 - 20 * k, 74, .035)) * hit(s, .001, .055), 2.4) * 1.1
    puff = tvf(noise(s, 2410 + k, .7), 130, 500 + 4200 * np.exp(-T(s) / .09)) * hit(s, .004, .14) * 1.7
    log = mix(s, (wood(.5, 310, 2415 + k, .07), .16, .55), (wood(.4, 285, 2418 + k, .05), .29, .25))
    return reverb(drive(pop + puff, 1.5) + log, .5, .14)


@sound('move.substitute', ja='変わり身の煙', en='Body replacement', var=2, dist=32)
def _(k):
    return _sub(k)


@sound('move.wall_step', ja='壁を駆ける音', en='Runs along the wall', var=4, vol=.45)
def _(k):
    s = .16
    return thump(s, 190 + 12 * k, 95, .012, .018) * .8 + smack(s, 2440 + k, 500, 2600 + 200 * k, .007) * .6


@sound('move.water_step', ja='水面を駆ける音', en='Runs on water', var=4, vol=.45)
def _(k):
    s = .28
    r = rng(2460 + k)
    x = tvf(noise(s, 2465 + k, .3), 700, 5200) * hit(s, .003, .030) * .7
    return x + drop(s, r.uniform(380, 520), r.uniform(1000, 1500), .004, .020) * .7 + drop(s, r.uniform(700, 900), r.uniform(1700, 2300), .055, .012) * .3


# ------------------------------------------------------------------ 流れる身のこなし

def _scrape(s, seed, lo, hi, tau, density):
    """地を削る音。低い胴鳴りの上に土の粒"""
    body = tvf(noise(s, seed, .6), lo, np.interp(T(s), [0, s], [hi, hi * .45])) * wobble(s, 34, .55, seed + 1) * hit(s, .012, tau)
    return bp(bp(body * 1.6 + grains(s, density * np.exp(-T(s) / tau), seed + 2, 420, 2300, (.002, .009)) * .5, 220, 2300), 200, 2600) * 1.5


@sound('move.slide', ja='滑り込む音', en='Slides in', var=3, vol=.85)
def _(k):
    s = .85
    return drive(thump(s, 150, 60, .02, .05) * .7 + smack(s, 2702 + k, 320, 2200, .014) * .6 + _scrape(s, 2705 + 5 * k, 260, 2500 + 160 * k, .24, 230), 1.5)


@sound('move.dash', ja='地を裂いて駆け出す音', en='Bursts into a sprint', var=4, vol=.9, dist=24)
def _(k):
    """疾駆: 地を蹴る重い一打 → 土がちぎれる → 体が風を割って遠ざかる"""
    s = .78
    t = T(s)
    kick = thump(s, 138 + 6 * k, 52, .022, .055) * 1.05 + smack(s, 2205 + k, 260, 2100, .016) * .75
    earth = grains(s, 210 * np.exp(-t / .07), 2212 + k, 320, 2600, (.002, .012)) * .42 + _scrape(s, 2216 + 5 * k, 260, 1900, .075, 240) * .55
    f = np.interp(t, [0, .05, .17, .42, s], [420, 900, 1750 + 90 * k, 900, 460])
    wind = tvf(noise(s, 2224 + k, .5), f * .5, f * 1.9, res=4) * swell(s, .085, 1, 2.1) * wobble(s, 13, .16, 2228 + k) * 1.35
    return drive(kick + bp(earth, 180, 2300) + bp(wind, 150, 3200), 1.45)


@sound('move.dash_side', ja='横へ滑り抜ける音', en='Darts sideways', var=4, vol=.8)
def _(k):
    """横疾り: 乾いた踏み込み → 低く短い風切り → 足が地をこする"""
    s = .54
    t = T(s)
    f = np.interp(t, [0, .035, .11, .26, s], [700, 1500, 2300 + 130 * k, 1000, 560])
    wind = tvf(noise(s, 2240 + k, .4), f * .55, f * 1.7, res=6) * swell(s, .05, 1, 2.6) * 1.35
    foot = thump(s, 175 + 8 * k, 80, .014, .028) * .8 + smack(s, 2246 + k, 420, 2500, .010) * .7
    rub = np.zeros(n(s))
    late = _scrape(s - .13, 2250 + 5 * k, 380, 2700 + 120 * k, .13, 260)
    rub[-len(late):] = late * .62
    return drive(foot + wind + rub, 1.35)


@sound('move.dash_air', ja='宙で身をひねる音', en='Twists through the air', var=3, vol=.75)
def _(k):
    """宙の瞬身: 土の音は無く、二度うねる風だけ"""
    s = .52
    t = T(s)
    f = np.interp(t, [0, .06, .15, .24, .33, s], [420, 1000, 1700 + 90 * k, 980, 1300, 520])
    x = tvf(noise(s, 2260 + k, .45), f * .55, f * 1.7, res=7) * swell(s, .07, 1, 2.0) * (1 - .45 * np.exp(-((t - .215) / .035) ** 2)) * 1.5
    return drive(x + thump(s, 260, 120, .02, .03) * .4, 1.25)


@sound('move.dash_brake', ja='踏ん張って滑る音', en='Skids to a stop', var=3, vol=.8)
def _(k):
    """踏ん張り: 踵が入り、土を押しながら重く遅くなっていく"""
    s = .66
    t = T(s)
    low = tvf(noise(s, 2275 + 5 * k, .6), 210, np.interp(t, [0, .12, .45, s], [2300 + 130 * k, 1900, 1000, 600])) * wobble(s, 30, .5, 2276 + 5 * k) * hit(s, .010, .19)
    body = bp(low * 1.7 + grains(s, np.interp(t, [0, .4, s], [300, 110, 30]), 2277 + 5 * k, 380, 2300, (.002, .010)) * hit(s, .004, .26) * .5, 200, 2600) * 1.5
    return drive(thump(s, 160, 70, .018, .04) * .7 + smack(s, 2280 + k, 300, 2000, .012) * .5 + body, 1.5)


@sound('move.slide_run', ja='地を滑る音', en='Slides along', var=4, vol=.5)
def _(k):
    s = .34
    return drive(_scrape(s, 2730 + 5 * k, 300, 2100 + 150 * k, .11, 170), 1.3)


@sound('move.slide_water', ja='水面を滑る音', en='Skims the water', var=3, vol=.7)
def _(k):
    s = .6
    r = rng(2760 + k)
    x = tvf(noise(s, 2762 + k, .4), 520, np.interp(T(s), [0, .06, s], [5200, 3400, 1300])) * swell(s, .05, 1, 2.2) * wobble(s, 28, .4, 2764 + k) * 1.2
    for i in range(6):
        x = x + drop(s, r.uniform(480, 950), r.uniform(1200, 2400), r.uniform(.04, .4), r.uniform(.010, .022)) * r.uniform(.08, .2)
    return x


@sound('move.leap_charge', ja='深くしゃがみ込む音', en='Coils to leap', var=2, vol=.6)
def _(k):
    s = .8
    rise = np.interp(T(s), [0, s], [240, 520 + 40 * k])
    strain = tvf(noise(s, 2780 + k, .6), rise, rise * 3.4, res=4) * wobble(s, 40, .7, 2782 + k) * swell(s, .75, 1.4, 1)
    return bp(drive(strain * 1.2 + thump(s, 110, 70, .03, .08) * .5 + grains(s, 40 + 120 * T(s) / s, 2784 + k, 400, 1900, (.002, .008)) * .35, 1.3), 120, 2200)


@sound('move.dive', ja='頭から落ちる風', en='Plunges down', var=2, vol=.8)
def _(k):
    s = .8
    f = np.interp(T(s), [0, .10, .45, s], [2100, 1500, 560, 420])
    return drive(tvf(noise(s, 2790 + k, .5), f * .5, f * 2.0, res=3) * swell(s, .22, 1, 1.6) * 1.5 + whoosh(s, 2792 + k, 420, 1900, .15, .6, .3, 1, 2) * .7, 1.3)


# ------------------------------------------------------------------ 鉤糸

def _steel(s, f, seed, tau=.05):
    """張った鋼の糸のうなり"""
    return modes(s, [f, f * 2.02, f * 3.07, f * 4.18, f * 5.35], [tau, tau * .8, tau * .6, tau * .45, tau * .3], [.5, 1, .8, .5, .35], seed=seed)


@sound('move.wire_shot', ja='鉤糸が飛ぶ', en='Hook line flies', var=3, vol=.8)
def _(k):
    s = .36
    f = np.interp(T(s), [0, .03, .14, s], [900, 2400 + 150 * k, 3600, 1500])
    zip_ = tvf(noise(s, 2600 + k, .3), f * .75, f * 1.3, res=10) * hit(s, .003, .075) * 1.7
    reel = grains(s, 220 * np.exp(-T(s) / .12), 2605 + k, 1400, 3600, (.0008, .003)) * .55
    return drive(smack(s, 2608 + k, 500, 2600, .010) * .7 + zip_ + reel + _steel(s, 520 + 20 * k, 2610 + k, .03) * .16, 1.3)


@sound('move.wire_bite', ja='鉤が食い込む', en='Hook bites', var=3, vol=.95, dist=32)
def _(k):
    s = .5
    hitm = modes(s, [640 + 30 * k, 1510, 2270, 3380], [.05, .045, .03, .02], [.7, 1, .8, .45], seed=2620 + k)
    grit = grains(s, 190 * np.exp(-T(s) / .06), 2622 + k, 500, 3000, (.001, .006)) * .6
    return reverb(drive(thump(s, 230, 95, .012, .03) * .8 + smack(s, 2624 + k, 500, 3600, .008) * .9 + hitm * .42 + grit, 1.7), .35, .10, hi=4200)


@sound('move.wire_taut', ja='糸が張る', en='Line snaps taut', var=3, vol=.6)
def _(k):
    s = .42
    creak = tvf(noise(s, 2630 + k, .5), 500, 1500, res=6) * wobble(s, 60, .9, 2632 + k) * hit(s, .010, .07)
    return drive(_steel(s, 300 + 24 * k, 2634 + k, .07) * .55 + creak * .8 + thump(s, 190, 110, .02, .04) * .5, 1.4)


@sound('move.wire_leave', ja='糸を離して飛ぶ', en='Leaps off the line', var=3, vol=.8)
def _(k):
    s = .55
    cloth = tvf(noise(s, 2640 + k, .6), 350, 1500) * wobble(s, 26, .8, 2642 + k) * swell(s, .22, 1, 2)
    return drive(whoosh(s, 2644 + 4 * k, 380, 2500 + 120 * k, .22, .8, .4, 1, 2.2) + cloth * .8 + _steel(s, 430, 2646 + k, .025) * .14, 1.3)


@sound('move.wire_snap', ja='糸が切れる', en='Line snaps', var=2, vol=.8)
def _(k):
    s = .4
    f = np.interp(T(s), [0, .12, s], [2600, 1100, 700])
    return drive(smack(s, 2650 + k, 700, 3800, .005) * 1.1 + _steel(s, 640 - 40 * k, 2652 + k, .035) * .4 + tvf(noise(s, 2654 + k, .3), f * .7, f * 1.4, res=8) * hit(s, .002, .06) * .9, 1.5)


@sound('move.wire_none', ja='鉤が空を切る', en='Hook finds no hold', var=2, vol=.7)
def _(k):
    # 掛かる所がない: 短く空を切って、手元の金具がかちりと戻る
    s = .3
    f = np.interp(T(s), [0, .05, s], [1500, 2300, 900])
    air = tvf(noise(s, 2690 + k, .3), f * .7, f * 1.4, res=6) * hit(s, .004, .05) * 1.1
    click = modes(s, [980 + 40 * k, 1730, 2600], [.018, .014, .010], [1, .7, .5], seed=2692 + k)
    return drive(air + np.roll(click * .7 + smack(s, 2694 + k, 700, 2600, .006) * .8, int(.075 * len(T(s)) / s)), 1.3)


@sound('move.wire_peg', ja='空に杭を打つ', en='Peg set in the air', var=2, vol=.9, dist=32)
def _(k):
    s = .7
    # 木の芯に響く拍子木のような一打と、薄い余韻
    knock = wood(.5, 520 + 30 * k, 2660 + k, .05)
    return reverb(drive(mix(s, (knock, 0, 1.0), (wood(.4, 780, 2662 + k, .03), .012, .4)) + thump(s, 260, 130, .015, .05) * .6 + swell(s, .12, 1, 3) * bp(noise(s, 2664 + k, .4), 900, 2400) * .22, 1.4), .8, .22, hi=3800)


@sound('move.wire_sling', ja='両の糸で撃ち出る', en='Slung from twin lines', var=2, dist=32)
def _(k):
    s = .8
    return drive(_steel(s, 196 + 12 * k, 2670 + k, .11) * .6 + thump(s, 180, 62, .03, .08) * .9 + whoosh(s, 2672 + 5 * k, 300, 3100, .18, 1, .4, 1, 2) * 1.2 + smack(s, 2676 + k, 400, 2800, .012) * .6, 1.6)


@sound('move.wire_land', ja='勢いを殺して降り立つ', en='Skids to a landing', var=2, vol=.9)
def _(k):
    s = .62
    skid = tvf(noise(s, 2680 + k, .5), 380, np.interp(T(s), [0, s], [2900, 900])) * hit(s, .008, .13) * 1.1
    return drive(thump(s, 140, 58, .025, .05) + smack(s, 2682 + k, 300, 2200, .012) * .6 + skid + grains(s, 170 * np.exp(-T(s) / .14), 2684 + k, 500, 3000, (.001, .008)) * .5, 1.5)


@sound('move.wind_loop', ja='耳元を過ぎる風', en='Wind rushes by', vol=.8, loop=True)
def _(k):
    s = 4.25
    t = T(s)
    c = 760 * 2 ** (.55 * np.sin(2 * np.pi * t / 4) + .35 * np.sin(2 * np.pi * t * .75 + 1.2))
    body = tvf(noise(s, 2690, .5), c * .5, c * 2.1) * (.75 + .25 * wobble(s, 5, .9, 2692))
    flutter = tvf(noise(s, 2694, .4), 900, 2600) * wobble(s, 17, .9, 2696) * .35
    return loop(body + flutter + bp(noise(s, 2698, .9), 180, 420) * .35)


# ---------------------------------------------------------------- 宵闇の外套
def nuno(s, seed, at, tau=.05, lo=260, hi=2600, slap=1.0):
    """厚い布がひとつはためく: 空気を叩く鈍い当たり、布の面の胴鳴り、擦れる尾"""
    a = np.maximum(T(s) - at, 0)
    on = (T(s) >= at) * np.minimum(1, a / .004)
    e = on * np.exp(-a / tau)
    body = tvf(noise(s, seed, .6), lo, np.minimum(hi, 700 + hi * np.exp(-a / (tau * .7))), res=5) * e
    pop = tvf(noise(s, seed + 1, .3), 380, 1500, res=6) * on * np.exp(-a / (tau * .32)) * slap
    rasp = bp(noise(s, seed + 2, .1), 2400, 6800) * on * np.exp(-a / (tau * 1.9)) * .16
    return body * 1.2 + pop * 1.3 + rasp


@sound('item.gaitou_wear', ja='外套を羽織る', en='Dons a cloak', var=2, vol=.8)
def _(k):
    s = .85
    x = whoosh(s, 2720 + 9 * k, 260, 1500, .28, .9, .5, 1.3, 2.0) * .55
    x = x + nuno(s, 2724 + 9 * k, .17, .075, 220, 2200) + nuno(s, 2727 + 9 * k, .33, .05, 320, 2600, .6) * .6
    m = np.zeros_like(x)            # 留め具を掛ける
    i = n(.52)
    m[i:] = modes(s, [1850, 2960, 4120, 5230], [.10, .07, .05, .03], [1, .6, .4, .25], seed=2730 + k)[:len(x) - i]
    return drive(x + m * .26, 1.3)


@sound('item.gaitou_off', ja='外套を脱ぐ', en='Sheds a cloak', vol=.7)
def _(k):
    s = .6
    return drive(whoosh(s, 2740, 300, 1700, .34, .8, .5, 1.6, 1.6) * .6 + nuno(s, 2744, .24, .07, 240, 2100, .7), 1.2)


@sound('item.gaitou_open', ja='外套が翼に開く', en='Cloak snaps open into wings', var=3, vol=1, dist=28)
def _(k):
    s = .95
    x = whoosh(s, 2750 + 11 * k, 200, 1300, .10, 1.1, .4, .7, 2.6) * .7
    x = x + nuno(s, 2753 + 11 * k, .035, .11, 170, 2500, 1.5) * 1.5 + nuno(s, 2756 + 11 * k, .135, .06, 260, 2900, .9) * .7
    x = x + thump(s, 165, 78, .045, .06) * .8 + nuno(s, 2759 + 11 * k, .30, .05, 340, 2600, .4) * .32
    return drive(x, 1.7)


@sound('item.gaitou_fold', ja='翼が畳まれる', en='Wings fold', var=2, vol=.75)
def _(k):
    s = .55
    return drive(whoosh(s, 2790 + 9 * k, 280, 1900, .22, .6, .5, 1.2, 2.2) * .6 + nuno(s, 2794 + 9 * k, .10, .055, 260, 2300, .8) + nuno(s, 2797 + 9 * k, .20, .035, 400, 2800, .5) * .5, 1.3)


@sound('item.gaitou_flap', ja='外套が翻る', en='Cloak billows', var=5, vol=.55)
def _(k):
    s = .42
    return drive(nuno(s, 2810 + 9 * k, .012, .055 + .008 * k, 230 + 20 * k, 2000 + 180 * k, .9) + nuno(s, 2814 + 9 * k, .09 + .012 * k, .035, 360, 2500, .5) * .5 + whoosh(s, 2817 + 9 * k, 260, 1300, .2, .5, .3) * .3, 1.2)


@sound('item.gaitou_loop', ja='外套が風にはためく', en='Cloak flutters in the wind', vol=.7, loop=True)
def _(k):
    s = 3.25
    r = np.random.default_rng(2860)
    x = tvf(noise(s, 2861, .5), 300, 1500) * (.16 + .12 * wobble(s, 9, .9, 2862))
    t, i = .02, 0
    while t < s - .12:      # 間のそろわない細かなはためき
        x = x + nuno(s, 2870 + 3 * (i % 14), t, r.uniform(.018, .034), 320, r.uniform(1500, 2700), .8) * r.uniform(.25, .8)
        t += r.uniform(.055, .125)
        i += 1
    return loop(x)
