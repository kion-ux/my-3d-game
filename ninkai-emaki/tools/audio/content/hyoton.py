"""氷遁。氷の音は三つでできている: 罅が氷の中を走る時の、高い音ほど先に届く「ちゅーん」という滑り（分散）／薄い板の澄んだ鳴り／霜が伸びる細かな軋み"""
from dsp import *
from nksound import sound
from parts import bell, drop, metal, smack, thump, whoosh, wood

PLATE = np.array([1, 1.58, 2.24, 2.92, 3.83, 5.07, 6.4])


def ita(s, f, seed, tau=.12, bright=.7):
    """氷の板ひとつの鳴り"""
    r = rng(seed)
    return modes(s, f * PLATE * r.uniform(.97, 1.03, 7), tau * np.array([1, .8, .6, .5, .36, .26, .18]), bright ** np.arange(7), seed) + hp(noise(s, seed + 1), 3200) * hit(s, .0002, .0035) * .8


def hibiki(s, seed, f0=5200, f1=230, tau=.035, ring=.12):
    """湖の氷に罅が走る音: 高い音が先、低い音が後から届く"""
    t = T(s)
    f = f1 + (f0 - f1) / (1 + t / tau) ** 1.6
    r = rng(seed)
    y = sum(np.sin(2 * np.pi * np.cumsum(f * k) / SR + r.random() * 6) * a for k, a in ((1, 1), (1.012, .6), (2.03, .3)))
    return y * hit(s, .0006, ring) + bp(noise(s, seed + 1), 2500, 12000) * hit(s, .0002, .006) * 1.2


def kishimi(s, rate, seed, hi=7200):
    """霜が伸びる軋み。細い結晶が次々に継ぎ足される"""
    return grains(s, rate, seed, 2200, hi, (.0006, .007), (.15, 1), q=11) + grains(s, np.asarray(rate) * .14, seed + 1, 900, 2600, (.003, .016), (.2, .8), q=9) * .7


def hahen(s, count, seed, spread=.5, lo=900, hi=4600, tau=.07):
    """破片がこぼれて鳴る。count 個を spread 秒の中へ、後ろほどまばらに"""
    r = rng(seed)
    y = np.zeros(n(s))
    for i in range(count):
        at = min(s - .08, spread * r.random() ** 1.7)
        L = min(s - at, .42)
        f = lo * (hi / lo) ** r.random()
        y += mix(s, (ita(L, f, seed + 10 + i, tau * (lo / f) ** .35 * r.uniform(.6, 1.4)), at, r.uniform(.15, 1) ** 1.5 * np.exp(-at / (spread * 1.1))))
    return y


def wari(s, seed, size=1.0):
    """氷塊がひとつ割れる: 鈍い芯 → 罅の滑り → 破片"""
    core = drive(modes(s, 210 / size * np.array([1, 1.7, 2.5, 3.6]), [.05 * size, .035, .022, .014], [1, .7, .5, .3], seed, bend=.3) * 1.4 + bp(noise(s, seed + 1, .4), 400, 5200) * hit(s, .0004, .018 * size) * 2, 2.2)
    return mix(s, (core, 0, 1), (hibiki(min(s, .5), seed + 2, 4800, 300 / size, .02, .07), .003, .5), (hahen(s - .012, int(13 * size), seed + 20, min(s * .6, .34 * size)), .012, .75))


# ---------------------------------------------------------------- 共通

@sound('hyoton.shatter', ja='氷が砕ける', en='Ice shatters', var=3, dist=32)
def _(k):
    s = .95
    return reverb(drive(wari(s, 100 + 60 * k, [1, .85, 1.15][k]), 1.4), .5, .14, hi=9000)


@sound('hyoton.freeze', ja='凍りつく', en='Something freezes solid', var=3, dist=24)
def _(k):
    s = .8
    t = T(s)
    up = kishimi(s, 420 * np.exp(-((t - .12) / .10) ** 2) + 60 * np.exp(-t / .3), 300 + 20 * k) * 1.5
    lock = modes(s, [760, 1130, 1690, 2410, 3900][k % 2:] + [5200], [.05, .10, .08, .06, .04, .03][:6 - k % 2], [1, .8, .6, .5, .3, .2][:6 - k % 2], 310 + k)
    return reverb(mix(s, (up, 0, 1), (lock, .17, .55), (bp(noise(.2, 312 + k), 700, 6000) * hit(.2, .0006, .012), .168, 1.3)), .5, .16, hi=9000)


@sound('hyoton.hit', ja='氷が刺さる', en='Ice bites in', var=3, dist=24)
def _(k):
    s = .4
    return drive(smack(s, 330 + k, 600, 5200, .010) * .9 + ita(s, [1250, 1420, 1100][k], 340 + 9 * k, .035) * .7 + thump(s, 180, 80, .02, .03) * .5, 1.5) + hahen(s, 5, 360 + 20 * k, .16) * .3


# ---------------------------------------------------------------- 白銀世界

@sound('hyoton.hakugin_sekai.kashiwade', ja='柏手が響く', en='A single clap rings out', dist=64)
def _(k):
    s = 3.4
    # 二つの掌が合う乾いた一発。余韻だけが、音のない世界の奥へ遠ざかる
    clap = bp(noise(.2, 400, .2), 700, 4600) * hit(.2, .0004, .012) * 2.4 + bp(noise(.2, 401, .2), 1100, 7000) * hit(.2, .0003, .004) * 1.6 + modes(.2, [420, 760, 1180], [.018, .012, .008], [1, .7, .5], 402)
    x = mix(s, (drive(clap, 2.2), 0, 1), (drive(clap, 2) * .5, .009, .5))
    ring = bell(1046, s, 403, 1.1) * env(s, (0, 0), (.05, .8), (.4, .5), (s, 0)) * .10
    return reverb(x + ring, 3.0, .50, lo=350, hi=7600, pre=.03)


@sound('hyoton.hakugin_sekai.shimo', ja='霜が地を走る', en='Frost races over the ground', dist=48)
def _(k):
    s = 2.6
    t = T(s)
    e = env(s, (0, 0), (.08, 1), (.9, .8), (1.7, .35), (s, 0))
    run = kishimi(s, 60 + 760 * e, 410) * 1.5
    air = tvf(noise(s, 414, .3), 1800, 3200 + 5200 * e, res=2) * e * .30 * wobble(s, 14, .6, 415)
    cr = np.zeros(n(s))
    for i, at in enumerate((.10, .34, .52, .83, 1.10, 1.42)):
        cr += mix(s, (hibiki(.4, 420 + 5 * i, 6800 - 500 * i, 420 + 60 * i, .018, .05), at, .5 * np.exp(-at / 1.2)))
    return reverb(run + air + cr, 1.2, .22, hi=9000)


@sound('hyoton.hakugin_sekai.chirin', ja='葉が凍って鳴る', en='A frozen leaf chimes', var=4, dist=24)
def _(k):
    s = .9
    f = [2093, 2349, 2794, 3136][k]
    return reverb(modes(s, f * np.array([1, 1.004, 2.76, 5.4]), [.22, .20, .09, .04], [1, .6, .3, .12], 440 + k) + kishimi(s, 90 * np.exp(-T(s) / .06), 450 + k) * .5, .9, .28, hi=11000)


@sound('hyoton.hakugin_sekai.toraware', ja='動きが氷に閉ざされる', en='Movement is sealed in ice', var=2, dist=48)
def _(k):
    s = 1.3
    t = T(s)
    grow = kishimi(s, 700 * np.exp(-((t - .14) / .09) ** 2), 460 + 9 * k) * 1.5
    up = sum(ita(.5, f, 470 + i + 9 * k, .11) * np.exp(-i * .1) for i, f in enumerate((620, 930)))
    lock = drive(modes(.6, 170 * np.array([1, 1.9, 2.8, 4.3]), [.10, .07, .05, .03], [1, .8, .6, .4], 480 + k, bend=.25) * 1.5 + bp(noise(.6, 481 + k, .3), 500, 6400) * hit(.6, .0005, .016) * 1.8, 2)
    return reverb(mix(s, (grow, 0, 1), (lock, .20, .9), (up, .205, .5), (hibiki(.5, 484 + k, 5200, 340, .02, .08), .21, .45)), .9, .20, hi=8500)


@sound('hyoton.hakugin_sekai.jihibiki', ja='氷の基壇がせり上がる', en='A foundation of ice heaves up', dist=128)
def _(k):
    s = 2.6
    t = T(s)
    rum = lp(noise(s, 500, 1.6), 170) * env(s, (0, 0), (.1, 1), (1.3, .8), (s, 0)) * 3.4 * wobble(s, 13, .5, 501)
    crunch = grains(s, 170 * np.exp(-t / .8), 502, 260, 2800, (.002, .022), (.2, 1)) * 1.1
    hit_ = drive(sine(glide(1.0, 120, 44, .08)) * hit(1.0, .001, .24) * 1.8, 2)
    return reverb(mix(s, (rum, 0, 1), (crunch, 0, .8), (hit_, .0, 1), (hibiki(.8, 504, 3600, 120, .05, .2), .02, .6), (hibiki(.8, 505, 4200, 150, .05, .2), .35, .4)), 1.8, .2, hi=4200)


@sound('hyoton.hakugin_sekai.sodatsu', ja='氷の屋根が開く', en='A roof of ice unfolds', dist=128)
def _(k):
    s = 2.4
    # 氷の軋みが寄り、屋根が開ききった所で大きな板がひとつ鳴る。重ねるほど高く呼ばれる
    pre = kishimi(.34, 60 + 700 * (T(.34) / .34) ** 2, 510) * 1.2
    body = drive(modes(s, 98 * np.array([1, 1.48, 2.02, 2.76, 3.9, 5.3]), [.55, .40, .30, .20, .13, .08], [1, .75, .6, .42, .3, .2], 511, bend=.12, bend_tau=.03) * 1.5 + bp(noise(s, 512, .5), 200, 3600) * hit(s, .001, .045) * 1.4, 1.8)
    glass = modes(s, 784 * np.array([1, 1.003, 1.498, 2.0, 2.76, 4.1]), [.70, .66, .5, .4, .2, .1], [1, .6, .5, .35, .3, .15], 513)
    return reverb(mix(s, (pre, 0, .9), (body, .26, 1), (glass, .262, .34), (hahen(1.4, 12, 520, .7, 1500, 5600), .28, .30)), 2.0, .24, hi=7000)


@sound('hyoton.hakugin_sekai.sourin', ja='塔の頂が天を突く', en='The spire pierces the sky', dist=128)
def _(k):
    s = 4.2
    run = sum(mix(s, (bell(f, 2.4, 540 + i, .6), .045 * i, .30 + .05 * i)) for i, f in enumerate((523, 587, 784, 880, 1046, 1175, 1568)))
    top = modes(s, 1568 * np.array([1, 1.002, 2.0, 2.756, 5.404]), [1.5, 1.4, .8, .5, .2], [1, .7, .3, .35, .12], 550)
    slide = tvf(noise(.6, 551, .2), 1200, 2400 + 8000 * (T(.6) / .6) ** 2, res=4) * swell(.6, .8, 2, 1.5) * .5
    return reverb(mix(s, (slide, 0, .8), (run, .05, .55), (top, .38, .55), (hibiki(.8, 552, 7800, 900, .03, .16), .38, .35)), 2.8, .34, hi=9500)


@sound('hyoton.hakugin_sekai.kodou', ja='自分の鼓動', en='Your own heartbeat')
def _(k):
    s = 1.0
    a = thump(.5, 92, 46, .035, .060, 2.0) + lp(noise(.5, 560, 1), 300) * hit(.5, .002, .02) * .8
    b = thump(.5, 108, 58, .030, .042, 1.8)
    return carry(mix(s, (a, 0, 1), (b, .27, .62)), .72, 110)


@sound('hyoton.hakugin_sekai.hyoushigi', ja='拍子木がひとつ鳴る', en='One strike of the wooden clappers', dist=48)
def _(k):
    s = 2.2
    x = wood(s, 1180, 570, .040) * 1.2 + modes(s, [590, 1190], [.05, .035], [.6, .5], 571)
    return reverb(drive(x, 1.6), 2.0, .40, lo=300, hi=8000, pre=.022)


@sound('hyoton.hakugin_sekai.hibi', ja='罅が入る', en='A crack appears', dist=32)
def _(k):
    s = .6
    return reverb(mix(s, (hibiki(.5, 580, 8200, 640, .014, .06), 0, 1), (ita(.4, 1900, 581, .04), .001, .5), (grains(.4, 130 * np.exp(-T(.4) / .08), 582, 2600, 9000, (.0004, .003)), .01, .9)), .8, .22, hi=10000)


@sound('hyoton.hakugin_sekai.hibi_dai', ja='塔に大きな罅が走る', en='A great crack runs down the tower', dist=128)
def _(k):
    s = 1.6
    # 上から下へ、罅の滑りが重なりながら大きくなる
    y = sum(mix(s, (hibiki(.7, 590 + 4 * i, 6400 - 700 * i, 300 - 34 * i, .03 + .008 * i, .10 + .03 * i), at, g)) for i, (at, g) in enumerate(((0, .6), (.07, .55), (.13, .7), (.19, .8), (.26, 1), (.33, 1.1))))
    groan = drive(saw(np.interp(T(s), [0, .4, s], [64, 47, 40]), s, 599) * wobble(s, 38, .8, 598), 3) * env(s, (0, 0), (.2, .5), (.5, .4), (s, 0)) * .4
    return reverb(drive(y + bp(groan, 90, 900), 1.4), 1.4, .20, hi=7500)


@sound('hyoton.hakugin_sekai.kudake', ja='白銀の世界が砕け落ちる', en='The silver world shatters and falls', dist=192, dens=3.0)
def _(k):
    s = 7.0
    t = T(s)
    split = drive(bp(noise(.9, 600, .25), 500, 9000) * hit(.9, .0004, .07) * 2.2 + hibiki(.9, 601, 7000, 170, .03, .16) * .9, 1.8)
    low = drive(sine(glide(2.2, 150, 36, .13)) * hit(2.2, .001, .50, .03) * 2.3 + bp(noise(2.2, 602, .8), 110, 1100) * hit(2.2, .001, .20) * 1.8, 2.2)
    # 一重ずつ崩れる塊と、それを覆って長く降る硝子の雨
    falls = sum(mix(s, (wari(1.3, 620 + 40 * i, 1.9 - .1 * i), at, g)) for i, (at, g) in enumerate(((.02, .8), (.22, .65), (.45, .75), (.70, .7), (.98, .6), (1.32, .45))))
    dens = np.interp(t, [0, .15, .9, 2.4, 4.6, s], [120, 420, 520, 190, 36, 0])
    rain = grains(s, dens, 610, 1700, 8600, (.002, .030), (.08, 1), q=16) * np.interp(t, [0, .2, 1.2, 3.4, s], [.3, .85, .8, .28, 0])
    land = lp(noise(s, 611, 1.4), 260) * env(s, (0, 0), (.5, .4), (1.1, 1), (2.0, .6), (3.6, 0), (s, 0)) * 2.0 * wobble(s, 12, .5, 612)
    late = hahen(4.2, 26, 700, 3.4, 1300, 6200, .12)
    return reverb(drive(mix(s, (split, 0, 1.1), (low, .004, 1.2), (falls, 0, .75), (rain, .03, .9), (land, 0, .7), (late, 1.6, .28)), 1.35), 2.4, .20, hi=8000)


# ---------------------------------------------------------------- 氷瀑

def umi(s, seed, lo, hi, top):
    """盛り上がる海: 低いうねりが持ち上がり、頂で泡が白く鳴る"""
    x = T(s) / s
    e = np.where(x < top, (x / top) ** 1.6, np.exp(-(x - top) / .07))
    return lp(noise(s, seed, 1.5), lo) * e * 3.2 + tvf(noise(s, seed + 1, .5), 260, 500 + hi * e, res=1.5) * e * wobble(s, 22, .45, seed + 2)


def tojiru(s, seed, size=1.0):
    """動いていた物が一瞬で氷になる: 軋みが駆け上がり、重い一枚が鳴って止まる"""
    t = T(s)
    up = kishimi(s, 640 * np.exp(-((t - .10) / .07) ** 2) + 70 * np.exp(-t / .25), seed) * 1.4
    f = 150 / size
    lock = drive(modes(s, f * np.array([1, 1.62, 2.4, 3.3, 4.7, 6.1]), np.array([.22, .16, .12, .08, .05, .03]) * size, [1, .8, .6, .45, .3, .2], seed + 3, bend=.2) * 1.4 + bp(noise(s, seed + 4, .4), 300, 5600) * hit(s, .0006, .022 * size) * 2, 2)
    return mix(s, (up, 0, .9), (lock, .15, 1), (hibiki(min(.8, s - .16), seed + 5, 5600, 260 / size, .025, .10 * size), .152, .5))


@sound('hyoton.hyoubaku.nami', ja='波が立ったまま凍る', en='A wave freezes as it stands', var=3, dist=64)
def _(k):
    s = 1.5
    return reverb(drive(mix(s, (umi(.42, 800 + 20 * k, 240, 3600, .75), 0, 1), (tojiru(1.1, 806 + 20 * k, .9 + .1 * k), .24, .95)), 1.3), .9, .18, hi=8000)


@sound('hyoton.hyoubaku.oonami', ja='大波が立ち上がる', en='A great wave rears up', dist=96)
def _(k):
    s = 1.6
    t = T(s)
    rum = drive(sine(np.interp(t, [0, .5, s], [34, 62, 40])) * env(s, (0, 0), (.45, 1), (.8, .5), (s, 0)) * 1.1, 1.8)
    return reverb(drive(umi(s, 870, 200, 5200, .46) * 1.1 + rum + grains(s, 90 * swell(s, .46), 875, 500, 3000, (.003, .02)) * .5, 1.4), 1.2, .18, hi=6500)


@sound('hyoton.hyoubaku.kooru', ja='瀑布が凍りつく', en='The cascade freezes solid', dist=96)
def _(k):
    s = 2.8
    drips = sum(mix(s, (ita(.7, 1300 * 1.17 ** i, 890 + i, .10), .34 + .045 * i, .30 * .9 ** i)) for i in range(9))
    return reverb(drive(mix(s, (tojiru(2.0, 880, 1.8), 0, 1.1), (drips, 0, .7), (hibiki(1.0, 886, 3400, 110, .06, .24), .30, .6)), 1.3), 2.0, .24, hi=8000)


@sound('hyoton.hyoubaku.hibi', ja='瀑布に罅が走る', en='Cracks race through the cascade', dist=96)
def _(k):
    s = 1.1
    y = sum(mix(s, (hibiki(.6, 900 + 4 * i, 6000 - 600 * i, 330 - 40 * i, .025, .09 + .02 * i), at, g)) for i, (at, g) in enumerate(((0, .8), (.13, .6), (.22, .75), (.30, .9), (.37, 1.1))))
    return reverb(drive(y, 1.3), 1.0, .2, hi=8000)


@sound('hyoton.hyoubaku.kuzure', ja='氷の瀑布が崩れ落ちる', en='The frozen cascade comes down', dist=128, dens=3.0)
def _(k):
    s = 4.6
    t = T(s)
    low = drive(sine(glide(1.6, 135, 40, .11)) * hit(1.6, .001, .34, .03) * 2.0 + bp(noise(1.6, 920, .8), 120, 1300) * hit(1.6, .001, .15) * 1.8, 2.2)
    falls = sum(mix(s, (wari(1.2, 930 + 40 * i, 2.0 - .12 * i), at, g)) for i, (at, g) in enumerate(((0, 1), (.17, .7), (.33, .85), (.55, .8), (.82, .55), (1.2, .4))))
    land = lp(noise(s, 921, 1.4), 300) * env(s, (0, 0), (.25, .4), (.55, 1), (1.3, .5), (2.6, 0), (s, 0)) * 2.6 * wobble(s, 12, .5, 922)
    rain = grains(s, np.interp(t, [0, .3, 1.4, 3.2, s], [200, 420, 160, 20, 0]), 923, 1500, 7600, (.002, .024), (.08, 1), q=14) * np.interp(t, [0, .3, 1.8, s], [.5, .9, .3, 0])
    return reverb(drive(mix(s, (low, .003, 1.2), (falls, 0, .95), (land, 0, .85), (rain, .02, .7)), 1.4), 1.8, .18, hi=7500)


# ---------------------------------------------------------------- 氷牙狼

def hoe(s, seed, f0, rise, size=1.0):
    """氷の喉を通る狼の声。三つの近い声と、硝子の倍音"""
    t = T(s) / s
    f = f0 * (1 + rise * np.sin(np.pi * np.minimum(1, t * 1.15)) ** .8) * (1 + .012 * np.sin(2 * np.pi * 5.5 * T(s)))
    e = env(s, (0, 0), (s * .16, 1), (s * .62, .85), (s, 0), curve=1.4)
    v = sum(drive(saw(f * r, s, seed + i) * wobble(s, 26 + 7 * i, .4, seed + 5 + i), 2.2) * a for i, (r, a) in enumerate(((1, 1), (1.007, .6), (.5, .5))))
    form = bp(v, 380 * size, 900 * size) + bp(v, 1200 * size, 2400 * size) * .5
    ice = np.sin(2 * np.pi * np.cumsum(f * 5.03) / SR) * .10 + np.sin(2 * np.pi * np.cumsum(f * 7.9) / SR) * .06
    return (form * 1.6 + ice + tvf(noise(s, seed + 9, .3), 900, 1600 + 2600 * e) * .18) * e


@sound('hyoton.hyougarou.call', ja='氷の群れが吼える', en='A pack of ice howls', dist=64)
def _(k):
    s = 2.0
    hole = drive(bp(noise(.6, 1000, .5), 180, 3800) * hit(.6, .0006, .045) * 2 + sine(glide(.6, 140, 52, .05)) * hit(.6, .001, .14) * 1.4, 2)
    return reverb(drive(mix(s, (hole, 0, 1), (hibiki(.7, 1002, 5200, 260, .03, .12), 0, .7), (hahen(.9, 14, 1010, .5), .03, .5), (hoe(1.1, 1030, 330, .55), .16, .75), (hoe(1.2, 1040, 262, .60), .30, .55), (hoe(1.0, 1050, 392, .50), .44, .40)), 1.3), 1.3, .24, hi=7000)


@sound('hyoton.hyougarou.run', ja='氷の爪が駆ける', en='Claws of ice race by', loop=True, dist=24)
def _(k):
    s = 1.38
    y = np.zeros(n(s))
    for i in range(4):
        for j, (dt, g) in enumerate(((0, 1), (.045, .7), (.125, .9), (.165, .6))):
            q = .16
            step = ita(q, 1500 + 260 * ((i * 3 + j) % 4), 1060 + i * 7 + j, .018) * .6 + bp(noise(q, 1090 + i * 5 + j, .4), 500, 5200) * hit(q, .0006, .012) * 1.3 + thump(q, 130, 70, .015, .022) * .5
            y += mix(s, (step, i * .27 + dt, g * .8))
    return loop(np.tile(y[:n(1.08)], 2)[:n(1.33)], .25)


@sound('hyoton.hyougarou.leap', ja='氷の狼が跳ぶ', en='An ice wolf leaps', var=2, dist=32)
def _(k):
    s = .55
    return drive(mix(s, (hoe(.42, 1110 + 20 * k, 420 + 50 * k, -.30, 1.15), 0, .9), (whoosh(.5, 1114 + k, 500, 4200, .45, .4, .5), 0, .8)), 1.5)


@sound('hyoton.hyougarou.kamu', ja='氷の牙が食い込む', en='Fangs of ice bite down', var=3, dist=40)
def _(k):
    s = 1.0
    snap = drive(bp(noise(.12, 1130 + k, .2), 800, 6400) * hit(.12, .0003, .008) * 2.2 + modes(.12, [640, 1180, 1900], [.02, .014, .01], [1, .7, .5], 1133 + k), 2)
    return reverb(drive(mix(s, (snap, 0, 1), (wari(.95, 1140 + 60 * k, 1.05), .05, .9)), 1.35), .6, .15, hi=8500)


# ---------------------------------------------------------------- 氷像身

@sound('hyoton.hyouzoushin.nokosu', ja='氷が姿を写し取る', en='Ice takes a likeness', dist=32)
def _(k):
    s = 1.3
    rise = mix(s, *[(ita(.35, 1250 * 1.09 ** i, 1200 + i, .07), .02 + i * .022, .34) for i in range(13)])
    return reverb(drive(mix(s, (rise, 0, 1), (kishimi(.5, 190, 1220), 0, .5), (bp(noise(.75, 1221, .6), 1400, 7000) * env(.75, (0, 0), (.05, 1), (.3, .5), (.75, 0), curve=1.6), .08, .75), (whoosh(.5, 1222, 300, 2200, .3, .5, .5), .06, .7)), 1.4), .9, .2, hi=8500)


@sound('hyoton.hyouzoushin.kudake', ja='氷の像が砕け散る', en='The ice statue bursts', dist=64)
def _(k):
    s = 1.9
    boom = drive(sine(glide(.7, 170, 46, .06)) * hit(.7, .001, .16) * 1.5 + bp(noise(.7, 1230, .5), 120, 2600) * hit(.7, .0008, .06) * 1.7, 2)
    return reverb(drive(mix(s, (boom, .02, 1), (wari(1.5, 1240, .8), 0, 1), (hahen(1.4, 34, 1250, .8), .06, .7), (hibiki(1.2, 1260, 4200, 300, .02, .2), .02, .5)), 1.5), 1.2, .2, hi=8000)


# ---------------------------------------------------------------- 吹雪

def kazeoto(s, seed, lo, hi, rate):
    """うねる吹雪。二つの共鳴が高さを変えながら泣く"""
    t = T(s)
    a = .5 + .5 * np.sin(2 * np.pi * rate * t + seed)
    b = .5 + .5 * np.sin(2 * np.pi * rate * 1.7 * t + seed * 2.3)
    base = bp(noise(s, seed, .8), 160, 1500) * (.7 + .5 * a)
    cry = tvf(noise(s, seed + 1, .3), 60, lo + (hi - lo) * a) - tvf(noise(s, seed + 1, .3), 60, (lo + (hi - lo) * a) * .6)
    fine = hp(noise(s, seed + 2, .2), 4200) * (.25 + .4 * b)
    return base * 1.1 + cry * .8 + fine * .30


@sound('hyoton.fubuki.start', ja='吹雪が噴き出す', en='A blizzard bursts out', dist=48)
def _(k):
    s = 1.2
    return drive(mix(s, (whoosh(1.1, 1300, 240, 3600, .30, .7, .6), 0, 1), (kazeoto(1.1, 1301, 500, 1500, 1.1) * env(1.1, (0, 0), (.12, 1), (.5, .7), (1.1, 0), curve=1.4), 0, .9), (hibiki(.6, 1305, 5000, 700, .04, .12), .02, .45)), 1.5)


@sound('hyoton.fubuki.loop', ja='吹雪が吹き荒れる', en='A blizzard howls', loop=True, dist=48)
def _(k):
    s = 4.6
    y = kazeoto(s, 1310, 520, 1500, .43)
    grain = np.zeros(n(s))
    g = rng(1320)
    for i in range(90):
        q = .05
        at = g.uniform(0, s - q)
        j = int(at * SR)
        p = ita(q, g.uniform(2600, 6200), 1330 + i, .008) * g.uniform(.05, .22)
        grain[j:j + len(p)] += p[:len(grain) - j]
    return loop(drive(y + grain, 1.2), .6)


@sound('hyoton.fubuki.gust', ja='雪の壁が駆け抜ける', en='A wall of snow races past', dist=64)
def _(k):
    s = 1.8
    boom = drive(sine(glide(.8, 120, 44, .08)) * hit(.8, .004, .2) * 1.4 + bp(noise(.8, 1340, .6), 90, 1500) * hit(.8, .004, .13) * 1.7, 2)
    return reverb(drive(mix(s, (boom, .03, 1), (whoosh(1.4, 1341, 300, 4200, .18, .9, .6), 0, 1.1), (hahen(1.3, 20, 1350, .6), .10, .45)), 1.5), 1.1, .16, hi=7500)


# ---------------------------------------------------------------- 氷刃刀

def haba(s, seed, f0=2700, bright=1.0):
    """氷の刃が空を切る: 薄い風と、刃そのものの澄んだ鳴り"""
    return mix(s, (whoosh(min(s, .34), seed, 700, 7600, .30, .7, .35), 0, 1.1), (ita(min(s, .5), f0, seed + 1, .10 * bright), .05, .42), (hp(noise(min(s, .3), seed + 2), 5200) * env(min(s, .3), (0, 0), (.06, 1), (.12, .5), (min(s, .3), 0), curve=1.8), .01, .5))


@sound('hyoton.hyoujintou.nuku', ja='氷の刀が生まれる', en='A blade of ice forms', dist=32)
def _(k):
    s = 1.6
    rise = mix(s, *[(ita(.3, 900 * 1.075 ** i, 1400 + i, .05), .05 + i * .021, .30) for i in range(17)])
    ring = modes(1.1, 1860 * np.array([1, 1.51, 2.02, 2.74, 3.9]), [.42, .32, .24, .15, .08], [1, .6, .5, .3, .2], 1420) * hit(1.1, .002, .5)
    return reverb(drive(mix(s, (rise, 0, 1), (kishimi(.45, 220, 1425), 0, .6), (hibiki(.5, 1428, 6200, 900, .03, .10), .42, .6), (ring, .43, .5), (whoosh(.4, 1429, 900, 7000, .3, .6, .4), .36, .8)), 1.4), .9, .18, hi=9500)


@sound('hyoton.hyoujintou.kiri', ja='氷の刀が空を裂く', en='An ice blade cuts the air', var=3, dist=32)
def _(k):
    s = .7
    return drive(mix(s, (haba(.6, 1440 + 7 * k, 2500 + 260 * k), 0, 1), (kishimi(.4, 130, 1460 + k), .12, .5)), 1.5)


@sound('hyoton.hyoujintou.kachi', ja='刃を返す', en='The blade turns', dist=24)
def _(k):
    s = .8
    return reverb(drive(mix(s, (ita(.6, 2300, 1470, .09), .012, .7), (ita(.5, 3420, 1471, .06), .05, .4), (wood(.2, 980, 1472), 0, .55)), 1.3), .7, .16, hi=9000)


@sound('hyoton.hyoujintou.suberu', ja='氷の上を滑り抜ける', en='A glide across the ice', dist=40)
def _(k):
    s = 1.2
    t = T(.8)
    rasp = bp(noise(.8, 1480, .2), 1800, 8200) * env(.8, (0, 0), (.03, 1), (.4, .6), (.8, 0), curve=1.5) * (.75 + .25 * np.sin(2 * np.pi * 31 * t))
    return drive(mix(s, (rasp, .02, .9), (haba(.8, 1482, 3100, 1.4), 0, 1), (whoosh(.8, 1484, 260, 3000, .22, .8, .5), 0, .9), (kishimi(.9, 160, 1486), .08, .7)), 1.5)


@sound('hyoton.hyoujintou.chiru', ja='氷の刀が散る', en='The ice blade falls away', dist=24)
def _(k):
    return reverb(drive(mix(1.4, (hibiki(.4, 1490, 5200, 700, .02, .06), 0, .5), (hahen(1.2, 26, 1491, .8, 1500, 6200, .05), .02, .9)), 1.2), .8, .2, hi=9500)


@sound('hyoton.hyoujintou.muhyou', ja='霜の林が立つ', en='A forest of frost rises', dist=48)
def _(k):
    s = 1.8
    boom = drive(sine(glide(.6, 150, 48, .05)) * hit(.6, .001, .13) * 1.3 + bp(noise(.6, 1500, .5), 120, 2400) * hit(.6, .0008, .05) * 1.5, 2)
    grow = mix(s, *[(wari(.6, 1510 + 30 * i, .6 + .1 * (i % 3)), .06 + .075 * i, .62 - .05 * i) for i in range(6)])
    return reverb(drive(mix(s, (boom, 0, 1), (grow, 0, 1), (kishimi(.9, 260, 1505), .03, .8), (hibiki(1.0, 1507, 5600, 260, .05, .2), .02, .5)), 1.5), 1.1, .18, hi=8500)


# ---------------------------------------------------------------- 氷針

@sound('hyoton.hyoushin.narabu', ja='氷の針が並ぶ', en='Ice needles line up', dist=24)
def _(k):
    s = 1.1
    # 十二本が、琴を下から撫でるように結ばれていく
    y = mix(s, *[(ita(.4, 1180 * 2 ** (i / 7.0), 1600 + 3 * i, .055), .01 + i * .0225, .42) for i in range(12)])
    return reverb(drive(mix(s, (y, 0, 1), (kishimi(.4, 170, 1640), 0, .4)), 1.2), .7, .18, hi=9500)


@sound('hyoton.hyoushin.utsu', ja='氷の針が飛ぶ', en='An ice needle flies', var=3, dist=24)
def _(k):
    s = .34
    return drive(mix(s, (ita(.3, 3300 + 420 * k, 1650 + 5 * k, .035), 0, .7), (whoosh(.26, 1660 + k, 1600, 9000, .16, .5, .3), 0, 1.1)), 1.4)


@sound('hyoton.hyoushin.sasaru', ja='氷の針が刺さる', en='An ice needle sticks', var=3, dist=24)
def _(k):
    s = .5
    return drive(mix(s, (bp(noise(.08, 1670 + k, .2), 900, 6000) * hit(.08, .0002, .006) * 2, 0, 1), (ita(.35, 2100 + 300 * k, 1675 + 5 * k, .06), .002, .6), (kishimi(.4, 210, 1690 + k) * env(.4, (0, 0), (.02, 1), (.4, 0), curve=1.8), .02, .6)), 1.4)


# ---------------------------------------------------------------- 霜走り

@sound('hyoton.shimobashiri.hashiru', ja='霜が地を走る', en='Frost races along the ground', dist=48)
def _(k):
    s = 1.7
    run = np.zeros(n(s))
    r = rng(1700)
    # 走るにつれて間が詰まり、棘は後ろから追って立つ
    for i in range(22):
        at = .16 + i * .030 + .01 * r.random()
        run += mix(s, (ita(.25, r.uniform(900, 3200), 1701 + 3 * i, .03 + .001 * i), at, .20 + .018 * i), (bp(noise(.06, 1770 + i, .4), 400, 3600) * hit(.06, .0004, .012) * 1.4, at + .01, .30 + .02 * i))
    palm = drive(sine(glide(.3, 150, 62, .03)) * hit(.3, .001, .06) * 1.2 + bp(noise(.3, 1800, .5), 150, 2400) * hit(.3, .0006, .03) * 1.4, 1.8)
    return reverb(drive(mix(s, (palm, 0, .9), (hibiki(1.1, 1801, 4600, 320, .07, .26), .12, .8), (run, 0, 1), (kishimi(1.0, 260, 1805), .13, .8), (whoosh(1.0, 1806, 300, 3800, .5, .5, .5), .08, .7), (wari(.7, 1810, .75), .83, .7)), 1.5), .9, .14, hi=8500)


# ---------------------------------------------------------------- 氷柱落とし

@sound('hyoton.tsurara_otoshi.kumo', ja='雪雲が渦を巻く', en='A snow cloud swirls', dist=48)
def _(k):
    s = 2.0
    return drive(mix(s, (kazeoto(1.9, 1820, 300, 820, 1.3) * env(1.9, (0, 0), (.16, 1), (1.0, .7), (1.9, 0), curve=1.4), 0, 1), (kishimi(1.2, 120, 1825), .15, .8), (mix(1.2, *[(ita(.35, 700 * 1.13 ** i, 1830 + i, .07), .10 + i * .07, .22) for i in range(10)]), .1, 1)), 1.4)


@sound('hyoton.tsurara_otoshi.ochiru', ja='氷柱が落ちる', en='An icicle falls', var=2, dist=40)
def _(k):
    s = .6
    return drive(mix(s, (hibiki(.3, 1850 + k, 4200, 800, .015, .05), 0, .7), (whoosh(.5, 1853 + k, 3800, 500, .62, .5, .4), .02, 1.2)), 1.5)


@sound('hyoton.tsurara_otoshi.sasaru', ja='氷柱が突き刺さる', en='An icicle spears the ground', var=3, dist=48)
def _(k):
    s = 1.1
    thud = drive(sine(glide(.35, 170 - 14 * k, 58, .03)) * hit(.35, .0008, .07) * 1.4 + bp(noise(.35, 1860 + k, .5), 140, 2600) * hit(.35, .0005, .03) * 1.6, 2)
    ring = modes(.9, (690 + 60 * k) * PLATE[:6], np.array([.20, .16, .11, .08, .05, .03]), [1, .7, .5, .35, .25, .15], 1865 + k)
    return reverb(drive(mix(s, (thud, 0, 1), (ring, .002, .5), (hahen(.9, 9, 1870 + 30 * k, .3), .012, .7)), 1.5), .7, .14, hi=8000)


# ---------------------------------------------------------------- 氷華盾

@sound('hyoton.hyoukajun.saku', ja='氷の花がひらく', en='A blossom of ice opens', dist=32)
def _(k):
    s = 1.6
    # 花びらの輪が三つ、和音になって順にひらく
    y = mix(s, *[(ita(.8, f, 1900 + i * 3 + j, .20), .05 + .085 * i + .012 * j, .42) for i, c in enumerate(((880, 1318, 1760), (1174, 1760, 2349), (1568, 2349, 3136))) for j, f in enumerate(c)])
    return reverb(drive(mix(s, (y, 0, 1), (kishimi(.6, 200, 1930), .02, .7), (whoosh(.5, 1931, 300, 2600, .35, .7, .5), 0, .8), (hibiki(.4, 1933, 5200, 700, .03, .08), .28, .4)), 1.3), .9, .18, hi=9500)


@sound('hyoton.hyoukajun.uke', ja='氷の花が受け止める', en='The ice blossom blocks', var=3, dist=40)
def _(k):
    s = .9
    clang = modes(.8, (980 + 90 * k) * PLATE[:6], np.array([.20, .15, .10, .07, .05, .03]), [1, .8, .6, .4, .3, .2], 1940 + k)
    return reverb(drive(mix(s, (clang, 0, .8), (bp(noise(.2, 1945 + k, .4), 260, 4200) * hit(.2, .0004, .02) * 2, 0, 1), (sine(glide(.25, 210, 90, .03)) * hit(.25, .0008, .05), 0, .9), (hahen(.7, 8, 1950 + 20 * k, .25), .01, .6)), 1.6), .6, .14, hi=8500)


@sound('hyoton.hyoukajun.chiru', ja='氷の花びらが飛び散る', en='Petals of ice fly off', dist=48)
def _(k):
    s = 1.5
    gust = whoosh(.9, 2000, 700, 6800, .20, .7, .5)
    fly = mix(s, *[(whoosh(.3, 2010 + i, 1800, 8800, .3, .5, .3), .05 + .028 * i, .30) for i in range(11)])
    return reverb(drive(mix(s, (wari(1.2, 2030, .85), 0, 1), (gust, 0, .9), (fly, 0, 1), (hahen(1.3, 22, 2050, .7, 1300, 5600), .05, .7)), 1.5), .9, .14, hi=8500)


# ---------------------------------------------------------------- 六花・天蓋

def suzu(s, f, seed, tau=1.0):
    """澄んだ鈴。二つの近い音がゆっくりうなる"""
    return modes(s, f * np.array([1, 1.0035, 2.0, 2.76, 4.12, 5.4]), tau * np.array([1, .94, .55, .42, .2, .1]), [1, .7, .30, .34, .14, .08], seed)


@sound('hyoton.rikka.tomaru', ja='指先に雪がとまる', en='A snowflake settles on a fingertip', dist=16)
def _(k):
    s = 1.4
    ten = suzu(1.2, 1760, 700, .30) * .8 + suzu(1.2, 880, 701, .16) * .6
    shimo = kishimi(s, 260 * np.exp(-((T(s) - .16) / .12) ** 2), 702) * 1.1
    return reverb(mix(s, (ten, .02, 1), (shimo, 0, .8), (bp(noise(.3, 703, .3), 500, 2600) * swell(.3, .3, 1, 2), 0, .25)), 1.2, .3, hi=10000)


@sound('hyoton.rikka.hanasu', ja='雪が空へ放られる', en='The snowflake is tossed to the sky', dist=32)
def _(k):
    s = 1.8
    nobi = tvf(noise(s, 710, .4), 380, 700 + 3400 * (T(s) / s) ** .7, res=3) * env(s, (0, 0), (.07, 1), (.5, .5), (s, 0)) * 1.2
    chiri = grains(s, 90 * env(s, (0, .2), (.25, 1), (s, 0)), 711, 2200, 9000, (.002, .02), (.2, 1), q=14) * .8
    slide = sine(glide(s, 440, 1500, .7)) * env(s, (0, 0), (.1, 1), (.9, .3), (s, 0)) * .13
    return reverb(nobi + chiri + slide, 1.8, .3, hi=9000)


@sound('hyoton.rikka.noboru', ja='空で結晶の枝が伸びる', en='Crystal branches spread across the sky', dist=128)
def _(k):
    s = 3.0
    t = T(s)
    # 枝が継ぎ足される軋みの波の上に、六つの鈴が駆けのぼる
    waku = kishimi(s, 60 + 700 * np.exp(-((t - .30) / .24) ** 2), 720) * 1.3 + bp(noise(s, 725, .8), 240, 1100) * env(s, (0, 0), (.25, 1), (.9, .4), (s, 0)) * .55
    rin = sum(mix(s, (suzu(2.2, f, 730 + i, .75), .05 + .055 * i, .34 + .06 * i)) for i, f in enumerate((587, 698, 880, 1047, 1175, 1397)))
    sita = modes(s, 147 * np.array([1, 1.5, 2.0, 3.0]), [.9, .7, .5, .3], [1, .7, .5, .3], 740) * swell(s, .12, 1, 1.2) * .7
    return reverb(waku + rin + sita, 2.6, .34, hi=9500)


@sound('hyoton.rikka.sora', ja='六花が空を覆い尽くす', en='The six-petaled crystal closes over the sky', dist=128)
def _(k):
    s = 4.4
    t = T(s)
    haru = drive(modes(s, 73 * np.array([1, 1.5, 2.02, 3.0, 4.1]), [1.3, 1.0, .8, .5, .3], [1, .8, .6, .4, .25], 750, bend=.10, bend_tau=.05) * 1.6 + bp(noise(s, 751, .6), 180, 3200) * hit(s, .004, .10) * 1.3, 1.6)
    # 膜が張る: 薄い板がいっせいに鳴り出し、長い和音になって残る
    maku = sum(ita(1.6, f, 760 + i, .30) * .6 for i, f in enumerate((622, 933)))
    wa = sum(np.sin(2 * np.pi * f * t + i) * wobble(s, 5, .5, 770 + i) for i, f in enumerate((293.7, 440, 587.3, 880, 1174.7))) * env(s, (0, 0), (.35, 1), (1.6, .6), (s, 0)) * .16
    kira = grains(s, 170 * env(s, (0, 1), (.8, .5), (s, 0)), 780, 2400, 9500, (.003, .03), (.1, 1), q=16) * .7
    return reverb(mix(s, (haru, 0, .9), (maku, .02, .7), (wa, 0, 1), (kira, 0, 1), (hibiki(.8, 781, 7000, 420, .04, .2), .01, .5)), 3.0, .34, hi=9000)


@sound('hyoton.rikka.oriru', ja='空が音もなく下りてくる', en='The sky descends without a sound', dist=128)
def _(k):
    s = 3.4
    t = T(s)
    # 押される空気の低いうなりが、近づくほど細く明るくなって、ぴたりと止む
    e = env(s, (0, 0), (.5, .5), (2.2, 1), (2.55, .10), (s, 0))
    osu = tvf(noise(s, 790, .9), 110 + 90 * t, 420 + 520 * (t / s) ** 2, res=3) * e * 2.2
    sasa = bp(noise(s, 791, 0), 2200, 7000) * e * .10 * wobble(s, 11, .7, 792)
    nari = sum(np.sin(2 * np.pi * np.cumsum(f * (1 + .10 * (t / s) ** 2)) / SR + i) * a for i, (f, a) in enumerate(((220, 1), (330.6, .7), (441.5, .5)))) * e * .20
    mishi = grains(s, 9 * e, 793, 500, 2200, (.006, .04), (.2, 1), q=9) * .8
    return reverb(osu + sasa + nari + mishi, 1.6, .24, hi=7000)


@sound('hyoton.rikka.fureru', ja='触れた所から時が止まる', en='Time stops at its touch', var=3, dist=48)
def _(k):
    s = 1.5
    t = T(s)
    f = (784, 880, 988)[k]
    hau = kishimi(s, 620 * np.exp(-((t - .10) / .08) ** 2) + 50 * np.exp(-t / .3), 800 + 12 * k) * 1.3
    tomaru = drive(modes(.6, 190 * np.array([1, 1.9, 2.9]), [.07, .05, .03], [1, .8, .5], 810 + k, bend=.2) + bp(noise(.6, 812 + k, .3), 500, 5200) * hit(.6, .0005, .012) * 1.3, 1.8)
    return reverb(mix(s, (hau, 0, 1), (tomaru, .13, .7), (suzu(1.3, f, 815 + k, .45), .135, .7), (ita(.6, f * 1.5, 818 + k, .08), .135, .35)), 1.4, .28, hi=9500)


@sound('hyoton.rikka.shizuka', ja='すべてが止まる', en='Everything comes to rest', dist=96)
def _(k):
    s = 3.0
    # 重い物が、触れずに止まる。押された空気だけが地を撫でて去る
    tome = drive(sine(glide(1.2, 92, 52, .10)) * hit(1.2, .012, .26) * 1.5 + lp(noise(1.2, 820, 1), 420) * hit(1.2, .01, .09), 1.5)
    kaze = tvf(noise(s, 821, .5), 260, 2200 * np.exp(-T(s) / .9) + 400, res=2) * env(s, (0, 0), (.10, 1), (1.0, .35), (s, 0)) * .9
    shimo = kishimi(s, 420 * np.exp(-((T(s) - .35) / .28) ** 2) + 26, 822) * .9
    return reverb(mix(s, (tome, 0, 1), (kaze, .02, 1), (shimo, .05, 1), (suzu(2.4, 440, 823, .9), .03, .16)), 2.2, .26, hi=8000)


@sound('hyoton.rikka.iki', ja='そっと息を吹きかける', en='A soft breath', dist=24)
def _(k):
    s = 1.5
    t = T(s)
    # 唇の隙間の細い息。声は混ぜない
    e = env(s, (0, 0), (.05, .9), (.30, 1), (.62, .35), (s, 0))
    fuu = tvf(noise(s, 830, .15), 620, 2600 + 1500 * e, res=2) * e + peak(noise(s, 831, .2), 1150, 5, 9) * e * .20
    return reverb(fuu * 1.1 + grains(s, 70 * env(s, (0, 0), (.4, 1), (s, 0)), 832, 3000, 9500, (.002, .015), (.1, .8), q=14) * .5, .9, .16, hi=9500)


@sound('hyoton.rikka.hibi', ja='六方へひびが走る', en='Cracks race out in six directions', dist=96)
def _(k):
    s = 1.3
    t = T(s)
    # 遅い一本目から、六本が追い抜きながら加速する。最後は息をのむ間で切れる
    y = np.zeros(n(s))
    for i, at in enumerate((.0, .13, .23, .31, .37, .42, .46, .49, .515)):
        y += mix(s, (hibiki(.5, 840 + 3 * i, 6200 + 260 * i, 300 + 70 * i, .02, .07), at, .45 + .06 * i), (ita(.3, 1250 + 190 * i, 870 + i, .03), at, .25))
    pishi = grains(s, 30 + 520 * np.clip(t / .5, 0, 1) ** 2 * (t < .56), 880, 900, 8000, (.0005, .006), (.2, 1), q=8) * 1.4
    return reverb(drive(y, 1.4) + pishi * env(s, (0, 1), (.56, 1), (.60, 0), (s, 0)), .9, .16, hi=9500)


@sound('hyoton.rikka.rin', ja='鈴の音ひとつ、空が光の粉になる', en='One clear bell, and the sky turns to shining dust', dist=192)
def _(k):
    s = 5.2
    t = T(s)
    # 主役は一つの「リン」。下を支える低い鳴りと、そのあと降りつもる粉の音
    rin = suzu(s, 1318.5, 890, 1.7) * 1.0 + suzu(s, 659.3, 891, 1.1) * .55
    ata = bp(noise(.3, 893, .1), 1500, 9000) * hit(.3, .0004, .006) * .9 + modes(.3, [3950, 5270, 7100], [.05, .04, .03], [.5, .4, .3], 894)
    soko = drive(modes(1.6, 110 * np.array([1, 1.5, 2.0, 3.0]), [.40, .30, .2, .14], [1, .7, .5, .35], 895, bend=.2) * 1.2 + lp(noise(1.6, 896, .7), 900) * hit(1.6, .003, .10) * 1.2, 1.5)
    hodoke = hahen(2.2, 46, 900, 1.3, 900, 6200, .12)
    kona = grains(s, 620 * np.exp(-t / .7) + 60 * np.exp(-t / 2.2), 950, 2000, 10000, (.002, .025), (.05, 1), q=15) * .9
    mau = tvf(noise(s, 951, .4), 500, 900 + 3600 * np.exp(-t / .9), res=2) * env(s, (0, 0), (.06, 1), (1.4, .35), (s, 0)) * .55
    return reverb(mix(s, (rin, 0, 1), (ata, 0, .8), (soko, 0, .75), (hodoke, .05, .62), (kona, .02, .8), (mau, .01, .8)), 3.4, .34, hi=10000)


# ---------------------------------------------------------------- 雪月花

def koto(s, f, seed, v=1.0):
    """爪で弾いた絃。押し手でわずかに上ずり、胴の木が鳴る"""
    y = pluck(f, s, .9975, .62, .11, seed) + .5 * pluck(f * 2.003, s, .996, .5, .2, seed + 1)
    dou = modes(s, [196, 262, 392, 587], [.10, .08, .06, .04], [.5, .5, .35, .2], seed + 2)
    return (y + dou * .30 + bp(noise(s, seed + 3), 2600, 8000) * hit(s, .0003, .004) * .5) * env(s, (0, 1), (s * .6, .8), (s, 0)) * v


def tachi(s, seed, up=False, w=.16):
    """刃が抜ける風。細く長い鋼の筋が一本、風の先を走る"""
    kaze = whoosh(s, seed, 520 if not up else 420, 5600 if not up else 7600, w, .8, .8)
    suji = tvf(noise(s, seed + 1, .1), 2400, 8200, res=5) * swell(s, w * .9, 5, 9) * .8
    hagane = modes(s, [2210, 3480, 5230, 7350], [.22, .16, .10, .06], [1, .7, .5, .3], seed + 2) * swell(s, w, 3, 1.2) * .14
    return kaze + suji + hagane


@sound('hyoton.setsugetsuka.kamae', ja='雪の降る音だけになる', en='Nothing but falling snow', dist=24)
def _(k):
    s = 1.3
    e = env(s, (0, 0), (.12, 1), (.42, .6), (s, 0))
    yuki = bp(noise(s, 1100, .3), 380, 2600) * e * .40 + grains(s, 120 * e, 1101, 2600, 8000, (.001, .008), (.1, .7), q=12) * .5
    koi = modes(.4, [1320, 2140, 3550, 5200], [.05, .04, .03, .02], [1, .7, .5, .3], 1102) * .55 + bp(noise(.4, 1103), 1200, 6500) * hit(.4, .0005, .006) * .7
    return reverb(mix(s, (yuki, 0, 1), (koto(1.2, 146.8, 1104, .75), .02, 1), (koi, .11, .8)), 1.5, .26, hi=8500)


@sound('hyoton.setsugetsuka.yuki', ja='一の太刀「雪」', en='First cut: Snow', dist=40)
def _(k):
    s = 1.8
    kaze = tachi(.7, 1110)
    # 鞘を離れる鋼の滑り
    nuku = tvf(noise(.3, 1115, .1), 1800 + 9000 * T(.3), 9500, res=7) * env(.3, (0, 0), (.03, 1), (.13, .5), (.2, 0)) * .8
    ochiru = grains(s, 260 * np.exp(-((T(s) - .42) / .22) ** 2), 1116, 1400, 6500, (.002, .02), (.1, .9), q=12) * .9
    return reverb(drive(mix(s, (nuku, 0, .9), (kaze, .02, 1.1), (koto(1.6, 293.7, 1117), .11, .9), (koto(1.6, 220, 1118), .115, .6), (ochiru, .02, .8)), 1.3), 1.6, .22, hi=9000)


@sound('hyoton.setsugetsuka.tsuki', ja='二の太刀「月」', en='Second cut: Moon', dist=48)
def _(k):
    s = 2.4
    # 地を蹴って浮く。絃を撫で上げて、頂で一拍とまり、円く落ちてくる
    keru = drive(sine(glide(.5, 150, 62, .06)) * hit(.5, .002, .08) + lp(noise(.5, 1120, .6), 900) * hit(.5, .002, .05), 1.6)
    nade = sum(mix(s, (koto(1.2, f, 1130 + 4 * i), .03 + .035 * i, .20 + .05 * i)) for i, f in enumerate((196, 220, 293.7, 311.1, 392, 440)))
    nobori = tvf(noise(.6, 1121, .4), 420, 1200 + 2600 * T(.6) / .6, res=2) * env(.6, (0, 0), (.16, .8), (.32, .25), (.6, 0)) * .7
    maru = tachi(.8, 1124, w=.12)
    tsuku = koto(1.7, 392, 1160, 1.1) + koto(1.7, 587.3, 1164, .6)
    kou = suzu(1.8, 1174.7, 1168, .8)
    return reverb(mix(s, (keru, 0, .8), (nade, 0, .8), (nobori, 0, .8), (maru, .30, 1.2), (tsuku, .41, .9), (kou, .43, .20)), 2.2, .28, hi=9000)


@sound('hyoton.setsugetsuka.hana', ja='三の太刀「花」', en='Third cut: Flower', dist=40)
def _(k):
    s = 1.8
    kaze = tachi(.7, 1170, up=True, w=.14)
    hira = grains(s, 150 * env(s, (0, 0), (.18, 1), (1.1, .2), (s, 0)), 1174, 500, 2600, (.006, .03), (.1, .7), q=5) * .8
    return reverb(drive(mix(s, (kaze, 0, 1.1), (koto(1.6, 440, 1175), .10, .8), (koto(1.6, 523.3, 1179), .16, .8), (hira, .05, .7)), 1.3), 1.8, .24, hi=9000)


@sound('hyoton.setsugetsuka.kiru', ja='霜の一線が刻まれる', en='A line of frost is drawn', var=3, dist=32)
def _(k):
    s = .8
    zan = drive(bp(noise(s, 1190 + k, .2), 500, 5600) * hit(s, .0008, .028) * 2 + modes(s, 230 * np.array([1, 1.8, 2.7]), [.06, .04, .03], [1, .7, .5], 1193 + k, bend=.3), 2.2)
    return reverb(mix(s, (zan, 0, .9), (ita(.6, (1240, 1390, 1110)[k], 1196 + k, .07), .004, .6), (kishimi(s, 460 * np.exp(-((T(s) - .14) / .09) ** 2), 1200 + 9 * k), 0, 1.0)), .7, .16, hi=9000)


@sound('hyoton.setsugetsuka.chin', ja='鍔が鳴る', en='The guard clicks home', dist=48)
def _(k):
    s = 2.2
    # 「チン」: 鍔と鯉口がひとつ鳴り、長く澄んで残る
    ata = bp(noise(.2, 1230, .1), 900, 9000) * hit(.2, .0002, .005) * 1.2 + modes(.2, [420, 760, 1240], [.030, .022, .016], [1, .8, .5], 1231) * 1.2
    chin = modes(s, 1975 * np.array([1, 1.004, 1.51, 2.13, 2.88, 3.9]), [.75, .70, .42, .30, .18, .10], [1, .6, .5, .42, .25, .16], 1232)
    return reverb(mix(s, (ata, 0, 1), (chin, .001, .8), (suzu(s, 987.8, 1234, .5), .002, .22)), 2.4, .30, hi=11000)


@sound('hyoton.setsugetsuka.saku', ja='氷の花が咲き満ちる', en='Ice blossoms burst into full bloom', dist=64)
def _(k):
    s = 3.4
    t = T(s)
    # 枝が一息に伸びる軋み → 何十の花がぽぽぽと開く → 和音
    nobi = kishimi(s, 900 * np.exp(-((t - .09) / .07) ** 2) + 60 * np.exp(-t / .5), 1240) * 1.4
    r = rng(1245)
    poro = np.zeros(n(s))
    for i in range(34):
        at, f = .03 + .55 * r.random() ** 1.4, float(r.choice([587.3, 784, 880, 1174.7, 1568, 1760]))
        poro += mix(s, (modes(.5, f * np.array([1, 2.01, 3.2]), [.16, .08, .04], [1, .4, .25], 1250 + i, bend=.25, bend_tau=.012), at, .13 + .10 * r.random()))
    hiraku = drive(bp(noise(1, 1290, .5), 220, 2600) * hit(1, .006, .13) * 1.5 + modes(1, 147 * np.array([1, 1.5, 2, 3]), [.24, .2, .14, .1], [1, .8, .6, .4], 1291, bend=.12), 1.5)
    wa = sum(mix(s, (koto(2.6, f, 1300 + 4 * i), .02 + .030 * i, .36)) for i, f in enumerate((146.8, 220, 293.7, 392, 440, 587.3, 880)))
    return reverb(mix(s, (nobi, 0, .8), (poro, 0, .9), (hiraku, 0, .75), (wa, 0, .95)), 2.6, .30, hi=9500)


@sound('hyoton.setsugetsuka.chiru', ja='花びらが風に散る', en='Petals scatter on the wind', dist=48)
def _(k):
    s = 3.2
    e = env(s, (0, 0), (.55, 1), (1.4, .6), (s, 0))
    kaze = tvf(noise(s, 1330, .5), 260, 900 + 2200 * e, res=2) * e * .9
    hira = grains(s, 130 * e, 1331, 700, 3800, (.004, .022), (.1, .8), q=5) * .9
    kori = grains(s, 26 * e, 1332, 2400, 7600, (.01, .05), (.1, .8), q=18) * .7
    return reverb(mix(s, (kaze, 0, .9), (hira, 0, .9), (kori, 0, .8), (koto(2.4, 293.7, 1335, .5), .10, .6), (koto(2.4, 311.1, 1339, .45), .52, .5)), 2.2, .28, hi=9000)
