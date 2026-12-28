"""篠突。雨・鞘・静けさ。鯉口だけが澄んだ金の音、囮はくぐもった木の音で、耳だけで聞き分けられる"""
from band import odaiko
from dsp import *
from nksound import sound
from parts import *


def rain(s, seed, near=1.0):
    """本降り。遠い面の音、葉と土を打つ粒、近くの大粒"""
    bed = bp(noise(s, seed, .35), 420, 5200) * (.8 + .2 * wobble(s, 1.2, .8, seed + 1))
    low = bp(noise(s, seed + 2, .8), 160, 620) * .55 * (.8 + .2 * wobble(s, .8, .9, seed + 3))
    fine = grains(s, 420, seed + 4, 1800, 7200, (.0006, .003), (.1, .6)) * .5
    big = grains(s, 34, seed + 5, 500, 2400, (.003, .012), (.2, 1.)) * .55 * near
    return bed * .55 + low + fine + big


def water(s, seed, f0=900, f1=420, n_=5, span=.12):
    r = np.random.default_rng(seed)
    return mix(s, *[(drop(.16, f0 * r.uniform(.7, 1.5), f1 * r.uniform(.8, 1.5), 0, r.uniform(.02, .05), seed + i), float(r.uniform(0, span)), float(r.uniform(.3, .9))) for i in range(n_)])


def scrape(s, seed, f0, f1, k=1.0):
    """刃が鞘を走る: 細い倍音の束が滑り上がる/下がる"""
    f = glide(s, f0, f1, s * .5)
    body = (sine(f) * .4 + sine(f * 1.504) * .26 + sine(f * 2.47) * .16) * (.6 + .4 * wobble(s, 90, .9, seed))
    return (body + bp(noise(s, seed + 1, .2), 1500, 7000) * .5) * k


@sound('yasha.shino.ame', ja='雨が降りしきる', en='Rain pours down', vol=.9, dist=24, loop=True)
def _(k):
    return loop(rain(6.5, 7101), .5)


@sound('yasha.shino.furidasu', ja='夜が、雨になる', en='Night turns to rain', vol=1, dist=64)
def _(k):
    s = 4.2
    up = rain(s, 7110) * env(s, (0, 0), (.9, .7), (1.5, 1), (4.2, 0))
    rumble = bp(noise(s, 7112, .9), 60, 260) * env(s, (0, 0), (.5, 1), (1.4, .4), (s, 0)) * 1.3
    big = mix(s, (odaiko(0), .02, .9), (water(1.0, 7113, 1100, 500, 9, .8), .1, .7))
    return reverb(up * .9 + rumble + big, 1.8, .28, lo=90)


@sound('yasha.shino.ashi', ja='草鞋が水たまりを踏む', en='Straw sandals tread a puddle', vol=.8, dist=20, var=3)
def _(k):
    s = .55
    return reverb(bp(noise(s, 7120 + k, .3), 380, 2800) * env(s, (0, 0), (.012, 1), (.06, .4), (.3, 0)) * .9 + water(s, 7130 + k * 7, 820, 360, 5, .10) + thump(s, 170, 82, .03, .07) * .6, .5, .12)


@sound('yasha.shino.fumi', ja='水が跳ねる', en='Water splashes underfoot', vol=1, dist=32, var=2)
def _(k):
    s = .8
    return reverb(bp(noise(s, 7140 + k, .3), 300, 3600) * env(s, (0, 0), (.008, 1), (.10, .5), (.5, 0)) * 1.1 + water(s, 7144 + k * 9, 980, 340, 9, .22) + thump(s, 150, 66, .04, .12) * .9, .7, .15)


@sound('yasha.shino.koiguchi', ja='鯉口が切れた', en='The guard clicks free!', vol=1, dist=48)
def _(k):
    # 澄んだ一音。0.12秒で用が済み、あとは細い余韻
    s = 1.5
    tick = smack(s, 7150, 1800, 6500, .004) * 1.3 + metal(s, 1480, 7151, .10, 1.2) * .9
    ring = modes(s, [1976, 2960, 3951, 5230], [.50, .34, .20, .12], [1, .55, .35, .2], 7152) * .55
    return reverb(tick + ring + wood(s, 640, 7153, .015) * .35, 1.4, .22, lo=400)


@sound('yasha.shino.saya_naru', ja='鞘が木の音で鳴る', en='The scabbard knocks, wood on wood', vol=.95, dist=48, var=2)
def _(k):
    s = .5
    a = wood(s, 250 - 18 * k, 7160 + k, .05) + bp(noise(s, 7164 + k, .5), 200, 900) * hit(s, .003, .04) * .5
    return reverb(mix(s, (a, 0, 1), (a, .085, .55)), .4, .10, hi=2400)


@sound('yasha.shino.nuku', ja='刃が鞘を走る', en='A blade runs its scabbard', vol=1, dist=48, var=2)
def _(k):
    s = 1.1
    run = scrape(.20, 7170 + k, 1250, 3300) * env(.20, (0, 0), (.02, .6), (.17, 1), (.20, 0))
    cut = whoosh(.42, 7174 + k, 500, 4600, .16, .5, .6, 2.6, 2.4)
    tone = modes(s, [2217, 3322, 4435], [.36, .24, .15], [1, .5, .3], 7178) * .35
    return reverb(mix(s, (run, 0, .9), (cut, .12, 1.5), (tone, .16, 1)) + thump(s, 190, 80, .03, .10) * .5, 1.3, .24)


@sound('yasha.shino.saya_iri', ja='刃が鞘へ帰る', en='The blade slides home', vol=.7, dist=24)
def _(k):
    s = .85
    return reverb(scrape(s, 7180, 2300, 1150, .8) * env(s, (0, 0), (.12, .55), (.6, .8), (.78, .2), (s, 0)), .6, .14)


@sound('yasha.shino.tsuba', ja='納刀の音', en='The guard meets the scabbard', vol=1, dist=64)
def _(k):
    s = 2.6
    hit_ = metal(s, 1108, 7190, .30, 1.1) + smack(s, 7191, 1500, 6000, .005) * 1.1 + wood(s, 420, 7192, .03) * .7
    ring = modes(s, [1108.7, 1661, 2217, 3320, 4430], [1.3, .9, .7, .4, .2], [1, .6, .5, .25, .12], 7193) * .7
    return reverb(hit_ + ring, 2.0, .3, lo=300)


@sound('yasha.shino.tomaru', ja='雨粒が、宙で止まる', en='Every raindrop stops in the air', vol=1, dist=64)
def _(k):
    # 雨音が吸われ、硝子のような粒が一斉に張る。あとは耳鳴りほどの高い和音
    s = 3.4
    suck = rain(.34, 7200) * env(.34, (0, .2), (.24, 1), (.33, 0), (.34, 0)) * .9
    r = np.random.default_rng(7201)
    glass = mix(s, *[(modes(.7, [f, f * 2.01], [.30, .12], [1, .3], 7202 + i), float(.30 + .16 * r.random() ** 2), float(r.uniform(.08, .28))) for i, f in enumerate(r.choice([1174.7, 1318.5, 1568, 1760, 2349.3, 2637], 26))])
    hum = sum(sine(np.full(n(s), f), phase=i) * a for i, (f, a) in enumerate(((293.66, .5), (440, .34), (587.33, .28), (880, .12)))) * env(s, (0, 0), (.34, 0), (.8, .5), (2.2, .4), (s, 0)) * (.85 + .15 * wobble(s, 5, .8, 7230))
    return reverb(mix(s, (suck, 0, 1.0), (glass, 0, 1.0), (hum, 0, .55), (thump(.6, 140, 60, .05, .22), .30, .8)), 2.2, .38, lo=150)


@sound('yasha.shino.modoru', ja='止まっていた雨が、一度に落ちる', en='The held rain falls all at once', vol=1, dist=64)
def _(k):
    s = 2.2
    slam = rain(s, 7240, 1.6) * env(s, (0, 0), (.03, 1.4), (.25, .7), (1.2, .3), (s, 0))
    body = bp(noise(s, 7242, .8), 110, 700) * env(s, (0, 0), (.02, 1.3), (.22, .3), (.8, 0), (s, 0))
    return reverb(slam + body + water(s, 7243, 900, 380, 14, .35) * .9 + thump(s, 120, 56, .05, .25, 2) * 1.0, 1.3, .2)


@sound('yasha.shino.amaashi', ja='雨脚が走り抜ける', en='A curtain of rain sweeps past', vol=1, dist=48, var=2)
def _(k):
    s = 1.5
    return reverb(rain(s, 7250 + 5 * k, .6) * swell(s, .42, 1.8, 1.8) * 1.3 + whoosh(s, 7252 + k, 240, 2200, .42, .8, .4) * .8, .9, .18)


@sound('yasha.shino.noboru', ja='雨が、昇りはじめる', en='The rain begins to rise', vol=1, dist=64)
def _(k):
    s = 3.6
    back = rain(s, 7260)[::-1] * env(s, (0, 0), (1.8, 1), (2.6, .8), (s, 0)) * .8
    rise = sum(sine(glide(s, f, f * 2, 1.6)) * a for f, a in ((146.8, .5), (220, .35), (293.7, .22))) * env(s, (0, 0), (1.6, .9), (2.6, .5), (s, 0))
    return reverb(back + rise * .8 + mix(s, (odaiko(1), 1.9, 1.0)), 2.0, .32, lo=90)


@sound('yasha.shino.mizukiri', ja='切っ先が水を斬り上げる', en='A blade cleaves up through water', vol=1, dist=64)
def _(k):
    # 差す（ひと雫）→ 溜め → 水ごと裂けて昇る
    s = 2.4
    dip = water(.5, 7300, 700, 300, 3, .08) * .7
    pull = bp(noise(s, 7301, .7), 90, 500) * env(s, (0, 0), (.15, .2), (.62, 1), (.70, 0), (s, 0)) * .7
    tear = bp(noise(s, 7302, .3), 500, 6500) * env(s, (0, 0), (.62, 0), (.68, 1.3), (1.0, .45), (1.9, 0), (s, 0))
    edge = scrape(.8, 7303, 520, 1900) * env(.8, (0, 0), (.05, 1), (.3, .4), (.8, 0)) * .5
    return reverb(pull + tear + mix(s, (dip, 0, 1), (edge, .60, 1), (thump(.7, 130, 52, .05, .22, 2), .62, 1.0)), 1.3, .24)


@sound('yasha.shino.waku', ja='水の輪が、すぼむ', en='A ring on the water draws inward', vol=.85, dist=32, var=3)
def _(k):
    # 水音を裏返したもの。すぼみ切った所で途切れ、次の刃を待たせる
    s = 1.0
    f = (587.3, 659.3, 784.0)[k]
    back = (water(s, 7310 + k * 5, 1200, 520, 7, .6))[::-1] * env(s, (0, .1), (.92, 1), (.97, 0), (s, 0))
    tone = sine(glide(s, f * .5, f, .5)) * env(s, (0, 0), (.9, .30), (.96, 0), (s, 0))
    return reverb(back * 1.1 + tone, .6, .16)


@sound('yasha.shino.nobori', ja='水の太刀が昇る', en='A blade of water rises', vol=1, dist=48, var=3)
def _(k):
    s = 1.4
    up = tvf(noise(s, 7320 + k, .3), lo=glide(s, 200, 1400, .12), hi=glide(s, 1800, 9000, .10)) * env(s, (0, 0), (.02, 1.3), (.16, .7), (.7, .12), (s, 0))
    ring = modes(s, [1244.5 * (1 + .06 * k), 1865, 2793], [.22, .16, .10], [.5, .4, .2], 7323 + k) * .35
    return reverb(up + ring + mix(s, (thump(.5, 170, 70, .03, .12, 2), 0, 1.0), (water(.8, 7326 + k, 1300, 560, 8, .5), .10, .7)), .9, .2)


@sound('yasha.shino.shizuka', ja='音という音が、水に沈む', en='Every sound sinks beneath the water', vol=1, dist=64)
def _(k):
    # 雨が吸い込まれ、低い脈が三つ打って、消える。その後には何も無い
    s = 4.6
    suck = rain(1.2, 7330) * env(1.2, (0, .7), (.5, .9), (1.1, 0), (1.2, 0)) * .8
    low = sine(glide(s, 98, 49, .5)) * env(s, (0, 0), (.4, .8), (2.4, .25), (s, 0)) * .6
    beat = thump(.7, 84, 40, .03, .20, 1) * 1.1
    return reverb(low + mix(s, (suck, 0, 1), (beat, 1.0, 1.0), (beat, 2.1, .7), (beat, 3.3, .42)), 2.2, .30, lo=50)


@sound('yasha.shino.hitoshizuku', ja='最後の一滴が、水に落ちる', en='One last drop meets the water', vol=1, dist=64)
def _(k):
    s = 2.6
    d = drop(.4, 1240, 620, 0, .06, 7340)
    halo = sum(sine(np.full(n(s), f)) * a for f, a in ((587.3, .20), (880, .12), (1174.7, .08))) * env(s, (0, 0), (.02, 1), (.5, .4), (s, 0))
    return reverb(mix(s, (d, .01, 1.2), (drop(.3, 1560, 900, 0, .04, 7341), .09, .4), (halo, 0, .8)), 3.0, .42, lo=200)


@sound('yasha.shino.shaku', ja='尺八がひと声', en='A lone shakuhachi', vol=.9, dist=64)
def _(k):
    # むら息から入り、四度を揺れながら昇って、息だけを残す
    return reverb(_breath(), 2.4, .36)


def _breath():
    s = 4.0
    x = T(s)
    f = np.interp(x, [0, .12, 1.05, 1.25, 1.75, 1.95, 4.0], [276, 293.7, 293.7, 349.2, 349.2, 392, 388])
    vib = 1 + .011 * np.sin(2 * np.pi * 5.1 * x) * np.interp(x, [0, .5, 1.0, 1.9, 2.6, 4], [0, .2, .8, .2, 1.3, .8])
    ph = 2 * np.pi * np.cumsum(f * vib) / SR
    a = env(s, (0, 0), (.07, .9), (.5, .7), (1.05, .8), (1.7, .7), (2.0, 1.0), (3.0, .6), (s, 0))
    tone = (np.sin(ph) + .34 * np.sin(2 * ph) + .16 * np.sin(3 * ph) + .06 * np.sin(4 * ph)) * a
    air = bp(noise(s, 7270, .3), 600, 3800) * a * (.16 + .5 * np.exp(-x / .05) + .10 * wobble(s, 9, 1, 7271))
    return tone * .7 + air


# ---- A級・S級の技

@sound('yasha.shino.hashiri', ja='水が壁になって走る', en='A wall of water races forth', vol=1, dist=48, var=2)
def _(k):
    s = 1.6
    rip = tvf(noise(s, 7400 + k, .3), lo=glide(s, 240, 900, .3), hi=glide(s, 2600, 7600, .25)) * env(s, (0, 0), (.02, 1.3), (.25, .8), (1.0, .3), (s, 0))
    body = bp(noise(s, 7402 + k, .8), 90, 480) * env(s, (0, 0), (.03, 1.1), (.4, .5), (1.2, 0), (s, 0))
    return reverb(rip + body + mix(s, (scrape(.4, 7404 + k, 900, 2400) * env(.4, (0, 0), (.04, 1), (.4, 0)), 0, .5), (water(1.2, 7406 + k, 1000, 420, 12, .9), .06, .8)), .9, .18)


@sound('yasha.shino.tsubame', ja='雨の燕が翻る', en='A swallow of rain wheels', vol=.9, dist=48, var=3)
def _(k):
    # 羽ばたき二つ、ひと声、風切り
    s = 1.0
    r = np.random.default_rng(7410 + k)
    flap = bp(noise(.09, 7412 + k, .4), 500, 3200) * env(.09, (0, 0), (.015, 1), (.09, 0))
    f0 = (2793, 3136, 2637)[k]
    x = T(.16)
    cry = np.sin(2 * np.pi * np.cumsum(np.interp(x, [0, .05, .16], [f0 * .82, f0 * 1.12, f0 * .7])) / SR) * env(.16, (0, 0), (.02, 1), (.09, .5), (.16, 0)) * .30
    wind = whoosh(.7, 7416 + k, 700, 5200, .24, .6, .5, 2.2, 2.0)
    return reverb(mix(s, (flap, 0, .9), (flap, .11, .7), (cry, .05, 1), (cry[::-1], .19, .55), (wind, .16, 1.1), (water(.6, 7419 + k * 3, 1500, 800, 4, .3), .2, .5)), .9, .22, lo=200)


@sound('yasha.shino.oto', ja='遅れて、斬った音がする', en='The sound of the cut arrives, late', vol=1, dist=64, var=2)
def _(k):
    # 無音の後に、斬撃の音だけが届く。頭は息を呑む間、すぐに鋼
    s = 1.8
    edge = whoosh(.36, 7430 + k, 900, 7600, .07, .4, .5, 3.0, 2.6)
    steel = metal(s, 1318 * (1 - .10 * k), 7432 + k, .34, 1.0) * .8 + modes(s, [1318, 1975, 2637, 3951], [.9, .6, .4, .2], [.8, .5, .3, .15], 7434 + k) * .4
    crack = smack(s, 7436 + k, 1100, 6200, .006) * 1.5
    return reverb(crack + steel + mix(s, (edge, 0, 1.6), (thump(.6, 150, 54, .03, .16, 2), 0, 1.1), (water(1.0, 7438 + k, 1300, 600, 9, .5), .05, .6)), 1.6, .28)


@sound('yasha.shino.gin', ja='銀の竹が、ざわめき立つ', en='A silver thicket rises and shivers', vol=1, dist=64, var=2)
def _(k):
    # 雨の一筋ずつが鋼に変わる: 細い金物が何十も、低い所から昇って鳴る
    s = 3.0
    r = np.random.default_rng(7450 + k)
    notes = [587.3, 698.5, 880, 1046.5, 1174.7, 1396.9, 1760, 2093, 2349.3]
    m = [(modes(1.1, [f, f * 2.76, f * 5.4], [.5, .22, .10], [1, .45, .2], 7452 + i + 60 * k), float(.05 + 1.35 * (i / 46) ** 1.3 + r.uniform(0, .05)), float(r.uniform(.10, .30))) for i, f in enumerate(notes[min(8, int(i / 46 * 6 + r.integers(0, 4)))] * r.uniform(.99, 1.01) for i in range(46))]
    rise = scrape(1.7, 7456 + k, 420, 2300, .6) * env(1.7, (0, 0), (1.2, .7), (1.6, .2), (1.7, 0))
    low = bp(noise(s, 7458 + k, .8), 80, 380) * env(s, (0, 0), (1.0, .8), (1.5, .5), (2.4, 0), (s, 0))
    return reverb(mix(s, *m, (rise, 0, .6)) + low * .8, 2.0, .34, lo=70)


@sound('yasha.shino.gin_furu', ja='刃の竹が、一斉に降る', en='The thicket of blades falls as one', vol=1, dist=64, var=2)
def _(k):
    # 風を裂いて落ち、水に立ち、ほどけて水に戻る
    s = 2.6
    fall = tvf(noise(.40, 7470 + k, .2), lo=glide(.40, 3200, 700, .2), hi=glide(.40, 9000, 4200, .2)) * env(.40, (0, 0), (.22, 1.2), (.34, .8), (.40, 0))
    r = np.random.default_rng(7472 + k)
    hits = [(smack(.5, 7474 + i, 1400, 7000, .004) + metal(.5, float(r.uniform(900, 2400)), 7480 + i, .10, 1.0) * .8, float(.20 + .26 * r.random() ** 1.6), float(r.uniform(.25, .7))) for i in range(22)]
    melt = rain(1.8, 7476 + k, 1.4) * env(1.8, (0, 0), (.10, 1.2), (.5, .5), (1.8, 0))
    return reverb(mix(s, (fall, 0, 1.1), *hits, (thump(.8, 118, 46, .04, .26, 2), .24, 1.4), (melt, .34, 1.0)), 1.5, .26)


@sound('yasha.shino.kumokiri', ja='雲が、裂ける', en='The clouds are cut in two', vol=1, dist=64)
def _(k):
    # 刃音は小さく、遠い。間を置いて、空が低く裂ける
    s = 4.6
    far = whoosh(.5, 7490, 700, 5200, .12, .5, .5, 2.4, 2.2)
    tear = tvf(noise(3.6, 7492, .7), lo=glide(3.6, 70, 40, 1.4), hi=glide(3.6, 2400, 260, 1.0)) * env(3.6, (0, 0), (.05, 1.2), (.7, .8), (2.2, .35), (3.6, 0)) * (.8 + .3 * wobble(3.6, 7, .9, 7493))
    sky = sum(sine(np.full(n(s), f)) * a for f, a in ((293.7, .16), (440, .13), (659.3, .10), (880, .06))) * env(s, (0, 0), (1.2, 0), (2.2, 1), (3.6, .6), (s, 0)) * (.85 + .15 * wobble(s, 4, .8, 7495))
    return reverb(mix(s, (far, 0, .9), (tear, .42, 1.3), (thump(1.4, 74, 30, .05, .5, 2), .42, 1.6), (odaiko(0), .43, .8)) + sky * .8, 2.6, .36, lo=34)


@sound('yasha.shino.kumoochi', ja='斬られた雲が、落ちてくる', en='The severed cloud comes down', vol=1, dist=64)
def _(k):
    # 前半は重くなっていく風、1.9秒で着く。水が一度に跳ね、霧の息だけが残る
    s = 5.0
    down = tvf(noise(1.95, 7500, .8), lo=glide(1.95, 160, 40, 1.0), hi=glide(1.95, 1500, 420, 1.0)) * env(1.95, (0, 0), (1.5, 1.0), (1.88, 1.3), (1.95, 0)) * (.8 + .3 * wobble(1.95, 5, .9, 7501))
    slam = rain(2.6, 7502, 1.6) * env(2.6, (0, 0), (.03, 1.6), (.4, .6), (2.6, 0))
    mist = bp(noise(3.0, 7504, .6), 260, 1500) * env(3.0, (0, 0), (.2, .7), (1.4, .4), (3.0, 0))
    return reverb(mix(s, (down, 0, 1.2), (thump(1.6, 82, 28, .05, .55, 2), 1.9, 1.9), (slam, 1.9, 1.1), (mist, 1.95, .5)), 2.0, .3, lo=30)
