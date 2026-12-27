"""店の音: 銭・算盤・布・包み紙・研ぎ・槌・商人の声"""
from dsp import *
from nksound import sound
from parts import *


def koin(s, k, base=2150, tau=.10):
    """寛永銭ふうの薄い青銅の円。低めの倍音を残して、小さなスピーカーでも「チャリ」と聞こえるように"""
    r = np.array([1, 1.47, 1.93, 2.41, 3.05, 3.9])
    d = np.concatenate([base * r, base * r * 1.013])
    t = np.tile(tau * np.array([1.3, 1, .8, .6, .4, .25]), 2)
    a = np.tile([.9, .8, .7, .5, .35, .2], 2)
    x = modes(s, d, t, a, 8800 + k) + modes(s, [base * .31, base * .46], [.03, .02], [.5, .4], 8850 + k)
    return x * hit(s, .0004, tau * 2) + bp(noise(s, 8870 + k), 1800, 6000) * hit(s, .0003, .006) * .8


def bara(s, count, seed, spread=.3, base=2150, low=.5):
    """何枚もの銭が続けて落ちる"""
    r = np.random.default_rng(seed)
    at = np.sort(r.uniform(0, spread, count) ** 1.25 * spread ** -.25)
    at -= at[0]
    return mix(s, *[(koin(min(.4, s), seed + i, base * r.uniform(.86, 1.16), r.uniform(.05, .12)), float(at[i]), float(r.uniform(.35, .9))) for i in range(count)],
               (bp(noise(spread + .1, seed + 77, .5), 250, 900) * env(spread + .1, (0, .2), (spread * .4, 1), (spread + .1, 0)) * low, 0, .5))


@sound('mise.zeni', ja='銭が台に落ちる', en='Coin drops on the tray', var=4, vol=.7, dist=8)
def _(k):
    s = .5
    x = koin(s, 10 + k, 1950 + 130 * k, .11) + wood(s, 300 + 20 * k, 8901 + k, .02) * .55
    r = koin(.3, 20 + k, 2050 + 110 * k, .05)
    return mix(s, (x, 0, 1), (r, .085, .42), (r, .135, .28), (r, .168, .18), (r, .19, .11))


@sound('mise.sashi', ja='銭差しが重く落ちる', en='String of coins thumps down', var=2, vol=.8, dist=8)
def _(k):
    s = .6
    return mix(s, (thump(.3, 210, 110, .02, .05), 0, .7), (wood(.3, 210, 8911 + k, .03), 0, .8), (bara(.5, 11, 8920 + k * 20, .10, 1850), .002, .8))


@sound('mise.zeni_harau', ja='銭をさらう', en='Coins are swept up', var=2, vol=.75, dist=8)
def _(k):
    s = .7
    r = bp(noise(s, 8940 + k, .4), 500, 3200) * env(s, (0, 0), (.10, 1), (.34, .6), (.5, 0), (s, 0))
    return mix(s, (r * wobble(s, 34, .7, 8941 + k, .3), 0, .55), (bara(.62, 14, 8950 + k * 20, .42, 2250, .2), .02, .85))


@sound('mise.zeni_hirou', ja='銭を懐に入れる', en='Coins go into the purse', var=3, vol=.7, dist=10)
def _(k):
    s = .45
    cl = bp(noise(.2, 8980 + k, .5), 300, 2200) * env(.2, (0, 0), (.03, 1), (.2, 0))
    return mix(s, (bara(.4, 4, 8985 + k * 9, .11, 2300, .1), 0, 1), (cl, .10, .5))


@sound('mise.zeni_dossari', ja='銭がどっさり入る', en='A heap of coins pours in', var=2, vol=.85, dist=12)
def _(k):
    s = 1.1
    return mix(s, (bara(1.0, 30, 9010 + k * 40, .62, 2050, .6), 0, 1), (thump(.3, 180, 95, .03, .06), .55, .6), (bp(noise(.25, 9009 + k, .5), 250, 1800) * hit(.25, .01, .08), .56, .5))


@sound('mise.zeni_nageru', ja='銭を置く', en='Coins are paid', var=2, vol=.7, dist=10)
def _(k):
    return bara(.6, 6, 9100 + 11 * k, .20, 2150, .3)


@sound('mise.tama', ja='算盤の珠が鳴る', en='Abacus bead clicks', var=4, vol=.55, dist=6)
def _(k):
    s = .14
    return wood(s, 1180 + 90 * k, 9120 + k, .012) + wood(s, 640 + 30 * k, 9130 + k, .010) * .5


@sound('mise.negiri_hajime', ja='算盤を振る', en='Abacus is shaken clear', vol=.8, dist=8)
def _(k):
    s = .75
    r = np.random.default_rng(9140)
    sha = [(wood(.10, r.uniform(800, 1500), 9141 + i, .010), .001 + i * .012 + r.uniform(0, .006), r.uniform(.3, .8)) for i in range(26)]
    return mix(s, *sha, (wood(.25, 420, 9170, .03), .42, 1.0), (wood(.25, 610, 9171, .03), .424, .6))


@sound('mise.negiri_pachi', ja='珠が決まる', en='Bead snaps home', vol=.95, dist=10)
def _(k):
    s = 1.0
    x = mix(s, (wood(.3, 760, 9180, .03), 0, 1.4), (wood(.3, 1240, 9181, .018), .001, .9), (bell(1318, .9, 9182, .35), .05, .30), (bell(1976, .9, 9183, .28), .13, .26))
    return reverb(x, .5, .14)


@sound('mise.negiri_hazure', ja='珠が外れる', en='Bead slips', vol=.85, dist=8)
def _(k):
    s = .5
    return mix(s, (wood(.2, 520, 9190, .02), 0, 1), (wood(.2, 390, 9191, .02), .09, .8), (wood(.2, 300, 9192, .03), .19, .9))


@sound('mise.nuno', ja='風呂敷を広げる', en='Cloth is spread out', vol=.8, dist=8)
def _(k):
    s = .6
    f = tvf(noise(s, 9200, .4), glide(s, 260, 600), glide(s, 1500, 3400)) * env(s, (0, 0), (.06, .8), (.12, .35), (.26, 1), (.42, .25), (s, 0))
    return f + mix(s, (bp(noise(.2, 9202, .5), 180, 900) * hit(.2, .004, .05), .30, .9))


@sound('mise.toru', ja='品を手に取る', en='Goods are lifted', var=3, vol=.6, dist=8)
def _(k):
    s = .28
    return mix(s, (bp(noise(.2, 9210 + k, .4), 420, 2800) * env(.2, (0, 0), (.05, 1), (.2, 0)), 0, .7), (wood(.15, 480 + 40 * k, 9215 + k, .015), .13, .6))


@sound('mise.tsutsumu', ja='品を紙に包む', en='Goods are wrapped in paper', var=2, vol=.8, dist=8)
def _(k):
    s = .9
    return mix(s, (paper(.34, 9220 + k, 190, 2300), 0, .9), (paper(.3, 9223 + k, 240, 2700), .26, .8), (bp(noise(.12, 9226 + k), 700, 3800) * hit(.12, .002, .03), .56, 1.0), (paper(.2, 9228 + k, 120, 2200), .62, .5))


@sound('mise.kuji_yaburu', ja='くじの封を破る', en='Seal is torn open', var=2, vol=.9, dist=14)
def _(k):
    s = .75
    r = tvf(noise(s, 9240 + k), glide(s, 700, 1500), glide(s, 2400, 4200)) * env(s, (0, 0), (.02, .7), (.10, .35), (.13, 1), (.26, .7), (.32, 0), (s, 0))
    return mix(s, (r * wobble(s, 90, .6, 9242 + k, .3), 0, 1), (grains(.4, 160, 9243 + k, 900, 3600), .02, .5), (paper(.35, 9245 + k, 150, 2600), .34, .7))


@sound('mise.kuji_atari', ja='大当たりの鈴', en='Winning bells ring', vol=.95, dist=20)
def _(k):
    s = 2.0
    x = [(bell(f, 1.6, 9260 + i, .6), i * .075, .5) for i, f in enumerate((880, 1175, 1318, 1760, 2349))]
    j = [(wood(.1, 1500 + 70 * i, 9270 + i, .008), .42 + i * .06, .25) for i in range(8)]
    return reverb(mix(s, *x, *j, (koto(587, 1.5, 9280), .0, .5), (koto(880, 1.5, 9281), .16, .5)), .9, .2)


@sound('mise.togu', ja='刃を研ぐ', en='Blade is honed', var=2, vol=.85, dist=14)
def _(k):
    s = 1.25
    out = []
    for i, (t, g) in enumerate(((0, .8), (.30, .9), (.60, 1.0))):
        q = .27
        x = tvf(noise(q, 9300 + k * 9 + i, .2), glide(q, 900, 1700), glide(q, 2600, 5200)) * env(q, (0, 0), (.05, .8), (.17, 1), (q, 0))
        out.append((x, t, g * .8))
        out.append((bp(noise(q, 9320 + k * 9 + i, .6), 260, 800) * env(q, (0, 0), (.06, 1), (q, 0)), t, .45))
    out.append((metal(.5, 1700, 9340 + k, .22, .8, 6), .86, .35))
    return mix(s, *out)


@sound('mise.tsuchi', ja='槌を打つ', en='Hammer rings on steel', var=3, vol=.9, dist=20)
def _(k):
    s = .9
    x = metal(s, 640 + 26 * k, 9350 + k, .30, .8) + thump(s, 230, 130, .012, .035) * .8 + smack(s, 9355 + k, 700, 3800, .008) * .7
    return reverb(mix(s, (x, 0, 1), (metal(.4, 660 + 26 * k, 9358 + k, .12, .7), .17, .22)), .5, .12)


@sound('mise.kemuri', ja='煙に紛れる', en='Vanishes in a puff', var=2, vol=.85, dist=16)
def _(k):
    s = .8
    x = tvf(noise(s, 9370 + k, .6), glide(s, 220, 120), glide(s, 2600, 500)) * env(s, (0, 0), (.012, 1), (.12, .55), (s, 0), curve=1.5)
    return x + thump(s, 170, 80, .05, .07) * .7


def koe(s, f, vowel, seed, breath=.12, buzz=1.0):
    """母音ふうの声。f=高さの列、vowel=(第一, 第二, 第三)の共鳴"""
    src = lp(saw(f, s, seed), 3800, 1) * buzz + noise(s, seed + 1, .3) * breath
    out = 0
    for v, q, g in zip(vowel, (90, 120, 190), (1.0, .62, .26)):
        out = out + bp(src, max(80, v - q), v + q, 1) * g
    return out


@sound('mise.koe', ja='声をかけられる', en='Someone greets you', var=3, vol=.55, dist=10)
def _(k):
    s = .36
    base = (205, 176, 232)[k]
    f = env(s, (0, base * .96), (.08, base * 1.10), (.20, base * 1.02), (s, base * .88))
    x = koe(s, f, ((520, 1250, 2500), (430, 1000, 2300), (600, 1500, 2700))[k], 9400 + k)
    return x * env(s, (0, 0), (.03, .8), (.12, .5), (.16, .95), (.26, .6), (s, 0))


def himei(s, lo, hi, seed, v):
    t = T(s)
    f = env(s, (0, lo), (.09, hi), (.40, hi * .96), (s, lo * .92)) * (1 + .018 * np.sin(2 * np.pi * 7.5 * t))
    return koe(s, f, v, seed, .30) * env(s, (0, 0), (.02, 1), (.40, .8), (s, 0))


@sound('mise.himei_onna', ja='商人が悲鳴を上げる', en='Merchant shrieks', vol=.7, dist=20)
def _(k):
    return reverb(himei(.62, 330, 540, 9420, (820, 1500, 2900)), .4, .12)


@sound('mise.himei_otoko', ja='商人が悲鳴を上げる', en='Merchant yelps', vol=.7, dist=20)
def _(k):
    return reverb(himei(.55, 180, 330, 9430, (700, 1200, 2500)), .4, .12)
