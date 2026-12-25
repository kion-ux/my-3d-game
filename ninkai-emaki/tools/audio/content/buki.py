"""刀と武器10種。重さが音の低さと長さに、材が鳴りに出るようにする"""
from dsp import *
from nksound import sound
from parts import *


def kusari(s, seed, rate=60, tau=.05, base=2300):
    """鎖の触れ合う音: 小さな鉄の輪が不規則に鳴る。rate は一秒あたりの数（数か、時間の列）"""
    r = rng(seed)
    x = np.zeros(n(s))
    dens = np.broadcast_to(np.asarray(rate, float), (n(s),))
    t = 0.0
    while t < s - .02:
        i = int(t * SR)
        d = max(dens[min(i, n(s) - 1)], .01)
        if d > 1:
            g = metal(.16, base * r.uniform(.78, 1.35), int(r.integers(1, 9999)), tau * r.uniform(.6, 1.3), .9, 6) * r.uniform(.25, 1) * min(1, d / 40)
            k = min(len(g), n(s) - i)
            x[i:i + k] += g[:k]
        t += r.exponential(1 / max(d, 4))
    return x


def slide(s, seed, a, b, lo0, lo1, hi=12000):
    """刃が鞘の内を走る"""
    return tvf(noise(s, seed), lo0 + (lo1 - lo0) * np.minimum(1, T(s) / b), hi) * env(s, (0, 0), (a, .5), (b * .92, 1), (b, 0), (s, 0))


# ------------------------------------------------------------ 振る

@sound('buki.swing_ninjatou', ja='忍者刀が走る', en='Ninjato flickers', var=4, vol=.75)
def _(k):
    s = .27
    return whoosh(s, 5010 + 10 * k, 820, 4900 + 320 * k, .34, .22, .8) + metal(s, 3700 + 160 * k, 5015 + k, .10, 1.1) * swell(s, .28, 1, 2) * .13


@sound('buki.swing_kodachi', ja='小太刀が翻る', en='Kodachi flicks', var=4, vol=.7)
def _(k):
    s = .23
    return whoosh(s, 5030 + 10 * k, 1050, 5600 + 380 * k, .32, .16, .9) + metal(s, 4300 + 210 * k, 5035 + k, .09, 1.2) * swell(s, .26, 1, 2) * .16


@sound('buki.swing_katana', ja='刀が唸る', en='Katana sings', var=4, vol=.85)
def _(k):
    s = .42
    # 樋鳴り: 振りの頂で、刃が笛のように一度だけ鳴る
    x = T(s) / s
    hi = sine(1500 + 90 * k + 420 * np.exp(-((x - .40) / .13) ** 2)) * np.exp(-((x - .40) / .10) ** 2) * .16
    return whoosh(s, 5050 + 10 * k, 640, 4300 + 300 * k, .38, .38, .75) + metal(s, 2950 + 140 * k, 5055 + k, .24, 1.1) * swell(s, .32, 1, 2) * .15 + hi


@sound('buki.swing_oodachi', ja='大太刀が風を割る', en='Odachi splits the wind', var=3, vol=.95, dist=24)
def _(k):
    s = .62
    return drive(whoosh(s, 5070 + 10 * k, 300, 2900 + 200 * k, .42, 1.05, .6) + metal(s, 1850 + 90 * k, 5075 + k, .34, .95) * swell(s, .38, 1, 2) * .15, 1.35)


@sound('buki.swing_naginata', ja='薙刀が弧を描く', en='Naginata sweeps', var=3, vol=.9, dist=24)
def _(k):
    s = .52
    return drive(whoosh(s, 5090 + 10 * k, 340, 3500 + 220 * k, .46, .75, .6) + wood(s, 410 + 20 * k, 5095 + k, .03) * .10 + metal(s, 2400 + 110 * k, 5097 + k, .22, 1) * swell(s, .42, 1.2, 2) * .12, 1.2)


@sound('buki.swing_bou', ja='棒が唸る', en='Staff hums', var=4, vol=.8)
def _(k):
    s = .36
    x = T(s) / s
    hum = sine(118 + 9 * k + 46 * np.exp(-((x - .42) / .2) ** 2)) * swell(s, .42, 2, 2) * .34
    return drive(whoosh(s, 5110 + 10 * k, 300, 1500 + 130 * k, .42, .85, .2) + hum, 1.3)


@sound('buki.swing_kama', ja='鎌が草を刈るように走る', en='Sickle reaps', var=3, vol=.75)
def _(k):
    s = .32
    return whoosh(s, 5130 + 10 * k, 900, 4600 + 300 * k, .36, .22, .75) + metal(s, 3300 + 180 * k, 5135 + k, .13, 1.1) * swell(s, .3, 1, 2) * .13 + kusari(s, 5137 + k, 34) * .20


@sound('buki.swing_kagi', ja='四本の爪が裂く', en='Four claws tear the air', var=4, vol=.75)
def _(k):
    s = .27
    one = whoosh(.20, 5150 + 10 * k, 1000, 5200 + 260 * k, .34, .2, .9)
    return mix(s, (one, 0, .8), (pitch(one, 1.09), .013, .65), (pitch(one, .93), .025, .6), (pitch(one, 1.17), .036, .5)) + metal(s, 4100 + 150 * k, 5158 + k, .08, 1.1) * swell(s, .3, 1, 2) * .12


@sound('buki.swing_kanabou', ja='金砕棒が唸りを上げる', en='Iron club bellows', var=3, vol=1, dist=28)
def _(k):
    s = .74
    x = T(s) / s
    hum = sine(74 + 5 * k + 40 * np.exp(-((x - .46) / .2) ** 2)) * swell(s, .46, 2, 2) * .6
    stud = whoosh(s, 5175 + k, 900, 2600, .46, 0, .3) * wobble(s, 38, .9, 5178 + k) * .35      # 鋲が風を刻む
    return drive(whoosh(s, 5170 + 10 * k, 170, 1050 + 90 * k, .45, 1.3, .15) + hum + stud, 1.6)


@sound('buki.swing_ougi', ja='鉄扇が空を切る', en='Iron fan whips', var=4, vol=.75)
def _(k):
    s = .28
    flut = tvf(noise(s, 5195 + k), 900, 3600) * wobble(s, 62 + 5 * k, .95, 5196 + k) * swell(s, .4, 1.4, 1.6) * .5
    return whoosh(s, 5190 + 10 * k, 560, 2700 + 260 * k, .36, .45, .4) + flut


# ------------------------------------------------------------ 当たる

@sound('buki.hit_wood', ja='棒が打ち据える', en='Staff cracks home', var=4, dist=28)
def _(k):
    s = .45
    x = wood(s, 385 + 26 * k, 5210 + k, .06) * 1.0 + thump(s, 205 + 9 * k, 96, .028, .05) * .8 + smack(s, 5215 + k, 420, 3600, .012) * .8
    return reverb(drive(x, 1.6), .32, .12, hi=4600)


@sound('buki.hit_kagi', ja='爪が掻き裂く', en='Claws rake', var=4, dist=24, low=.25)
def _(k):
    s = .40
    rip = sum(np.roll(tvf(noise(s, 5230 + 5 * k + i), 1500 + 380 * i + 3000 * np.exp(-T(s) / .04), 11000) * hit(s, .001, .035), int(.011 * i * SR)) for i in range(4)) * .55
    return reverb(drive(rip + smack(s, 5238 + k, 500, 2800, .012) * .8 + thump(s, 180, 90, .02, .035) * .5 + metal(s, 3600 + 170 * k, 5239 + k, .09, 1) * .10, 1.6), .28, .12)


@sound('buki.hit_kanabou', ja='金砕棒が砕く', en='Iron club crushes', var=3, dist=40, dens=3.2)
def _(k):
    s = 1.05
    x = thump(s, 190 - 8 * k, 44, .040, .15, 3.2) * 1.15 + smack(s, 5250 + 7 * k, 300, 3000, .024, 4)
    iron = metal(s, 620 + 40 * k, 5253 + k, .30, .7) * .42
    crush = grains(s, 460 * np.exp(-T(s) / .07), 5256 + k, 380, 3600, (.001, .011)) * .85
    return reverb(drive(x + iron + crush, 2.0), .7, .16, hi=3800)


@sound('buki.hit_fundou', ja='分銅がめり込む', en='Weight slams in', var=3, dist=28)
def _(k):
    s = .6
    x = thump(s, 240 + 12 * k, 104, .025, .06, 2.8) + smack(s, 5270 + 7 * k, 480, 3600, .012, 3.4) + metal(s, 1180 + 70 * k, 5273 + k, .13, .8) * .30
    return reverb(drive(x, 1.8) + kusari(s, 5276 + k, 70 * np.exp(-T(s) / .14)) * .35, .35, .13, hi=5200)


# ------------------------------------------------------------ 決め手

@sound('buki.kagenuki', ja='影を抜ける', en='Slips past like a shadow', dist=24)
def _(k):
    s = .62
    air = tvf(noise(s, 5290, .4), 260 + 2600 * np.exp(-((T(s) - .11) / .07) ** 2), 1200 + 6200 * np.exp(-((T(s) - .11) / .08) ** 2)) * env(s, (0, 0), (.09, 1), (.20, .35), (.46, .05), (s, 0))
    cloth = tvf(noise(s, 5293), 900, 3400) * wobble(s, 40, .9, 5294) * env(s, (0, .2), (.10, .8), (.30, .1), (s, 0)) * .45
    cut = mix(s, (metal(.4, 3900, 5295, .16, 1.2) * .24, .12, 1))
    return reverb(drive(air * 1.3 + cloth, 1.4) + cut, .5, .2, hi=8000)


@sound('buki.ukenagashi', ja='刃を受け流す', en='Blade turned aside', var=2, dist=36)
def _(k):
    s = 1.0
    # 刃と刃が擦れて滑り、高く抜ける
    f = 2200 + 1500 * np.minimum(1, T(s) / .22)
    rub = tvf(noise(s, 5310 + k), f * .85, f * 1.9, res=6) * env(s, (0, .3), (.03, 1), (.20, .75), (.26, 0), (s, 0)) * 1.1
    ring = metal(s, 2650 + 130 * k, 5313 + k, .42, 1.2) * .46 + mix(s, (metal(.7, 3500 + 90 * k, 5315 + k, .30, 1.1) * .34, .20, 1))
    return reverb(drive(rub + ring + smack(s, 5317 + k, 1800, 8000, .005) * .7, 1.3), .9, .22, hi=9000)


@sound('buki.spin', ja='棒が風車のように回る', en='Staff whirls', var=3, vol=.8, dist=20)
def _(k):
    s = .34
    x = T(s) / s
    hum = sine(126 + 8 * k + 40 * np.exp(-((x - .5) / .22) ** 2)) * swell(s, .5, 2, 2) * .35
    return drive(whoosh(s, 5330 + 10 * k, 300, 1300 + 110 * k, .5, .9, .2) + hum, 1.25)


@sound('buki.fundou', ja='分銅が唸って回る', en='Chain weight whirls', var=3, vol=.8, dist=20)
def _(k):
    s = .40
    return whoosh(s, 5350 + 10 * k, 420, 1900 + 150 * k, .46, .6, .3) + kusari(s, 5355 + k, 52 * swell(s, .45, 1.2, 1.4) + 6) * .42


@sound('buki.karamu', ja='鎖が巻き付く', en='Chain wraps tight', vol=.75, dist=28)
def _(k):
    s = .85
    r = kusari(s, 5370, env(s, (0, 60), (.18, 170), (.32, 120), (.36, 4), (s, 1)), .045, 2100)
    lock = mix(s, (metal(.4, 1500, 5373, .12, .8) * .6, .33, 1), (smack(.2, 5374, 500, 3800, .010), .33, .8), (thump(.3, 230, 120, .02, .04), .33, .7))
    return reverb(drive(r * .9 + lock, 1.5), .4, .14, hi=7000)


@sound('buki.taguru', ja='鎖を手繰り寄せる', en='Chain yanked in', vol=.75, dist=28)
def _(k):
    s = .75
    snap = metal(s, 1250, 5380, .16, .8) * .5 + smack(s, 5381, 700, 5200, .008) + thump(s, 260, 130, .02, .05) * .7
    run = kusari(s, 5384, env(s, (0, 20), (.05, 150), (.34, 130), (.50, 20), (s, 1)), .035, 2600)
    return reverb(drive(snap + run * .8 + mix(s, (whoosh(.4, 5387, 380, 2200, .5, .8, .4), .04, .8)), 1.5), .35, .12, hi=7000)


@sound('buki.ooaogi', ja='大きく扇いだ風が吹き抜ける', en='A great gust', dist=36, dens=2.6)
def _(k):
    s = 1.5
    g = env(s, (0, 0), (.10, 1), (.36, .75), (.8, .25), (s, 0))
    wind = tvf(noise(s, 5400, .8), 130, 420 + 1900 * np.exp(-((T(s) - .14) / .20) ** 2), res=4) * g * 1.7
    leaf = tvf(noise(s, 5403), 2400, 9000) * wobble(s, 17, .8, 5404) * env(s, (0, 0), (.22, .5), (.9, .18), (s, 0)) * .4
    clap = mix(s, (smack(.3, 5406, 700, 4200, .010), .02, .7), (metal(.5, 2100, 5407, .16, .9) * .25, .02, 1))
    return reverb(drive(wind + thump(s, 150, 70, .05, .12) * .7, 1.5) + leaf + clap, .7, .16, hi=5200)


@sound('buki.ougi_open', ja='鉄扇が開く', en='Iron fan snaps open', var=2, vol=.85, dist=20)
def _(k):
    s = .42
    ribs = mix(s, *[(metal(.12, 3100 + 95 * i + 40 * k, 5420 + i, .022, 1.0, 6) * .5 + wood(.12, 1250 + 40 * i, 5440 + i, .008) * .4, .006 + .011 * i, .5 + .05 * i) for i in range(10)])
    stop = mix(s, (metal(.28, 2500 + 60 * k, 5455, .12, 1) * .5, .125, 1), (smack(.2, 5456 + k, 900, 5200, .006), .122, .8))
    return reverb(ribs + stop + tvf(noise(s, 5458 + k), 1400, 6000) * env(s, (0, 0), (.10, .7), (.13, .1), (s, 0)) * .4, .3, .14, hi=8000)


@sound('buki.ougi_close', ja='鉄扇を閉じる', en='Iron fan claps shut', var=2, vol=.8, dist=20)
def _(k):
    s = .40
    ribs = mix(s, *[(metal(.10, 3900 - 85 * i + 40 * k, 5470 + i, .016, 1.0, 6) * .4, .006 + .008 * i, .4 + .05 * i) for i in range(10)])
    clap = mix(s, (metal(.28, 1750 + 60 * k, 5485, .08, .9) * .6, .092, 1), (wood(.2, 880, 5486, .020), .090, .9), (smack(.2, 5487 + k, 700, 4200, .007), .090, .7))
    return reverb(ribs + clap, .3, .14, hi=8000)


# ------------------------------------------------------------ 抜く・納める

@sound('buki.draw_blade', ja='刀を抜き放つ', en='Blade drawn', var=2, dist=20)
def _(k):
    s = 1.0
    click = mix(s, (metal(.2, 3500, 5501 + k, .04, 1) * .5, .0, 1), (wood(.2, 820, 5502, .016), .0, .7))
    return reverb(click + mix(s, (slide(.5, 5504 + k, .02, .20, 1700, 6400) * .85, .035, 1), (metal(.7, 3000 + 120 * k, 5506, .36, 1.2) * .42, .22, 1)), .8, .2, hi=9000)


@sound('buki.sheath_blade', ja='刀を鞘へ納める', en='Blade slides home', var=2, dist=20)
def _(k):
    s = .75
    return reverb(slide(s, 5514 + k, .05, .33, 5400, 1700) * .5 + mix(s, (wood(.3, 640, 5516, .034), .34, 1), (metal(.4, 2600 + 90 * k, 5517, .11, .9) * .4, .343, 1)), .7, .17, hi=8000)


@sound('buki.draw_heavy', ja='大物を担ぎ下ろす', en='Heavy weapon unslung', var=2, dist=24)
def _(k):
    s = .95
    strap = tvf(noise(s, 5521 + k, .3), 320, 2200) * wobble(s, 28, .8, 5522 + k) * env(s, (0, 0), (.05, .8), (.24, .4), (.34, 0), (s, 0)) * .9
    iron = mix(s, (metal(.7, 1050 + 60 * k, 5524, .24, .85) * .5, .26, 1), (thump(.4, 170, 84, .03, .06), .25, .8), (whoosh(.4, 5525 + k, 260, 1500, .4, .8, .2), .12, .7))
    return reverb(drive(strap + iron, 1.3), .5, .15, hi=5600)


@sound('buki.sheath_heavy', ja='大物を背に負う', en='Heavy weapon slung', var=2, dist=24)
def _(k):
    s = .75
    strap = tvf(noise(s, 5531 + k, .3), 320, 2000) * wobble(s, 24, .8, 5532 + k) * env(s, (0, 0), (.06, .7), (.26, .6), (.40, 0), (s, 0)) * .9
    seat = mix(s, (metal(.4, 900 + 50 * k, 5534, .12, .8) * .4, .30, 1), (wood(.3, 340, 5535, .04), .30, .8), (thump(.3, 180, 100, .02, .05), .30, .8))
    return reverb(drive(strap + seat, 1.3), .4, .13, hi=5000)


@sound('buki.draw_pole', ja='長柄を構える', en='Polearm swung ready', var=2, dist=20)
def _(k):
    s = .62
    return reverb(drive(mix(s, (whoosh(.42, 5541 + k, 300, 1800, .5, .8, .25), 0, 1), (wood(.3, 460 + 25 * k, 5543, .045), .30, .9), (smack(.2, 5544 + k, 500, 2600, .010), .30, .5)), 1.3), .35, .13, hi=5200)


@sound('buki.sheath_pole', ja='長柄を背に差す', en='Polearm stowed', var=2, dist=20)
def _(k):
    s = .50
    rub = tvf(noise(s, 5551 + k, .3), 380, 2400) * env(s, (0, 0), (.05, .7), (.18, .5), (.24, 0), (s, 0)) * .8
    return reverb(drive(rub + mix(s, (wood(.3, 390 + 20 * k, 5553, .05), .20, 1), (thump(.2, 190, 120, .02, .035), .20, .5)), 1.3), .32, .12, hi=4600)


@sound('buki.draw_chain', ja='鎖をさばく', en='Chain let loose', var=2, vol=.6, dist=20)
def _(k):
    s = .85
    fall = kusari(s, 5561 + k, env(s, (0, 30), (.08, 150), (.36, 90), (.55, 16), (s, 2)), .05, 2300) * .9
    return reverb(drive(fall + mix(s, (metal(.4, 1400, 5564 + k, .10, .8) * .4, .40, 1), (thump(.2, 210, 120, .02, .04), .40, .5)), 1.3), .35, .13, hi=8000)


@sound('buki.sheath_chain', ja='鎖を束ねる', en='Chain gathered up', var=2, vol=.5, dist=20)
def _(k):
    s = .70
    return reverb(drive(kusari(s, 5571 + k, env(s, (0, 60), (.12, 130), (.30, 150), (.42, 30), (s, 1)), .032, 2500) * .8 + mix(s, (smack(.2, 5574 + k, 400, 2400, .012), .40, .5)), 1.2), .3, .12, hi=7000)


@sound('buki.draw_claw', ja='爪を締め上げる', en='Claws strapped on', var=2, dist=20)
def _(k):
    s = .72
    strap = lambda q: tvf(noise(.24, q, .2), 500, 3000) * env(.24, (0, 0), (.04, 1), (.13, .4), (.16, 0), (.24, 0))
    return reverb(drive(mix(s, (strap(5581 + k), 0, .7), (strap(5583 + k), .15, .7), (metal(.5, 3300 + 130 * k, 5585, .20, 1.1) * .45, .30, 1), (pitch(metal(.5, 3300 + 130 * k, 5586, .16, 1.1), 1.12) * .35, .325, 1), (smack(.2, 5587 + k, 900, 5000, .006), .30, .5)), 1.2), .4, .16, hi=8000)


@sound('buki.sheath_claw', ja='爪を外す', en='Claws unstrapped', var=2, dist=20)
def _(k):
    s = .52
    return reverb(drive(tvf(noise(s, 5591 + k, .2), 500, 2800) * env(s, (0, 0), (.05, .9), (.17, .4), (.22, 0), (s, 0)) + mix(s, (metal(.3, 2700 + 90 * k, 5593, .08, 1) * .4, .22, 1), (wood(.2, 700, 5594, .02), .22, .5)), 1.2), .3, .13, hi=7000)


@sound('buki.draw_fan', ja='扇を抜く', en='Fan drawn from the sash', var=2, vol=.85, dist=16)
def _(k):
    s = .36
    return reverb(tvf(noise(s, 5601 + k, .1), 800, 4200) * env(s, (0, 0), (.04, .8), (.10, .5), (.14, 0), (s, 0)) * .8 + mix(s, (metal(.2, 2600 + 90 * k, 5603, .05, 1) * .4, .12, 1), (wood(.2, 980, 5604, .016), .12, .7)), .25, .12, hi=8000)


@sound('buki.sheath_fan', ja='扇を帯に差す', en='Fan tucked away', var=2, vol=.8, dist=16)
def _(k):
    s = .32
    return reverb(tvf(noise(s, 5611 + k, .1), 700, 3600) * env(s, (0, 0), (.05, .8), (.12, .5), (.16, 0), (s, 0)) * .8 + mix(s, (wood(.2, 720, 5613, .022), .14, .8), (smack(.1, 5614 + k, 400, 2400, .008), .14, .4)), .25, .12, hi=6000)
