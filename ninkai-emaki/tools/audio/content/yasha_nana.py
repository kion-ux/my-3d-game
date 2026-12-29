"""名無。どこまでも浅い水と、星だけで組む。足音は水、刃は細い硝子、合図は星の音。大きな音ほど、出る前に一度すべてが静まる。
約束: 声は無い（面に口が無い）。人の気配は「衣擦れ」だけ。星の音の高さは七つに決まっていて、技の番号と揃う。
消える星は下へ、戻る星は上へ滑る。目を閉じても、消えたか戻ったかが分かる"""
from blocks import tsurigane
from dsp import *
from nksound import sound
from parts import *

# 七つの星の高さ（D の都節を、二つ上のオクターブで）
NANA = [587.3, 622.3, 784.0, 880.0, 932.3, 1174.7, 1244.5]


def oki(x, sec=2.6, wet=.30):
    """岸の無い水の上。遠くまで行って、ほとんど帰ってこない響き"""
    return reverb(x, sec, wet, lo=130, hi=5600, pre=.040)


def chikaku(x, sec=.8, wet=.16):
    """水の面のすぐ上"""
    return reverb(x, sec, wet, lo=160, hi=7200, pre=.010)


def hoshi(s, f, seed, tau=.9, kata=.0008):
    """星の音。薄い硝子の縁。わずかにずれた二つの高さが、ゆっくりうなる"""
    x = modes(s, f * np.array([1, 1.0032, 2.76, 5.40, 8.93]), tau * np.array([1, .95, .42, .20, .10]), [1, .8, .30, .12, .05], seed)
    return x * (1 - np.exp(-T(s) / max(kata, 1e-4))) + bp(noise(s, seed + 1), 5000, 12000) * hit(s, .0004, .003) * .10


def pocha(s, seed, f=420, g=1.0):
    """水に、ひと足。面が割れて、すぐ閉じる"""
    a = bp(noise(s, seed, .3), 500, 4200) * hit(s, .001, .020) * .8
    b = mix(s, (drop(.3, f, f * 1.9, .0, .022), .012, .9), (drop(.3, f * 1.5, f * 2.6, .0, .013), .034, .5))
    return (a + b + grains(s, 70 * env(s, (0, 0), (.01, 1), (min(.25, s * .6), 0), (s, 0)), seed + 3, 900, 4200, (.004, .016), (.1, .5)) * .5) * g


def shibuki(s, seed, at=0.0, k=1.0, tall=.35):
    """水が立って、落ちる"""
    t = env(s, (0, 0), (at + .001, 0), (at + .02, 1), (at + tall, .45), (min(s, at + tall * 2.4), .05), (s, 0))
    x = tvf(noise(s, seed, .25), 300, 1200 + 5200 * t) * t
    return (x + grains(s, 150 * t, seed + 1, 700, 4600, (.004, .022), (.15, .8)) * .55) * k


def kinu(s, seed, at=.4, lo=400, hi=3600, k=1.0):
    """衣擦れ"""
    return tvf(noise(s, seed, .25), lo, hi) * swell(s, at, 1.4, 1.8) * wobble(s, 16, .55, seed + 1) * k


def yoruno(s, seed, lo=60, hi=420, k=1.0):
    """夜が動く。形の無い、低い風"""
    return bp(noise(s, seed, .7), lo, hi) * wobble(s, 2.4, .5, seed + 1) * k


def ha(s, seed, f=2400, at=.10, k=1.0):
    """薄い刃。金より、張った水が切れる音"""
    a = whoosh(s, seed, f * .3, f * 2.4, at / s, .5, .7, 3.4, 4.2)
    return (a * 1.2 + mix(s, (metal(s - at, f, seed + 1, .16, 1.2, 6) * .30 + hoshi(s - at, f * 1.5, seed + 2, .22) * .22, at, 1))) * k


def ma(x, at, d=.10):
    """大きな音の前の、一瞬の静けさ"""
    t = np.arange(len(x)) / SR
    return x * (1 - np.clip((t - (at - d)) / .02, 0, 1) * np.clip((at - t) / .004, 0, 1) * .96)


# ---------------------------------------------------------------- 本人と、水の上

@sound('yasha.nana.ashi_ko', ja='水の上を歩く', en='Footsteps on still water', vol=.55, dist=22, var=5)
def _(k):
    s = .55
    return chikaku(pocha(s, 9100 + 7 * k, (420, 470, 390, 505, 440)[k], .9) + modes(s, [210 + 14 * k, 334], [.05, .03], [.5, .3], 9103 + 7 * k) * .4, .9, .18)


@sound('yasha.nana.ashi', ja='見えない足が、水を踏む', en='An unseen step on the water', vol=1, dist=40, var=3)
def _(k):
    # 闇の中の、ただひとつの手がかり。輪の広がりが耳にも残る
    s = 1.5
    ring = mix(s, *[(hoshi(1.0, NANA[(k * 2) % 7] * .5, 9140 + 5 * k + i, .30) * .30, .06 + .13 * i, .8 ** i * .6) for i in range(4)])
    return oki(pocha(s, 9141 + 9 * k, 330, 1.2) + thump(s, 150, 84, .03, .06) * .6 + ring, 1.8, .30)


@sound('yasha.nana.rei', ja='静かに、礼をする', en='A quiet bow', vol=.7, dist=24)
def _(k):
    s = 2.4
    return oki(kinu(s, 9160, .25, k=.5) * env(s, (0, 1), (1.3, 1), (1.7, 0), (s, 0)) + mix(s, (hoshi(1.6, NANA[0], 9161, .8, .004), .9, .32), (drop(.4, 480, 900, 0, .03), 1.5, .35)), 2.4, .28)[:n(s)]


@sound('yasha.nana.nuku', ja='杖から、刃が抜ける', en='A blade slips from the cane', vol=.9, dist=32)
def _(k):
    s = 1.7
    slide = tvf(noise(s, 9170, .1), 1800 + 2600 * np.clip(T(s) / .42, 0, 1), 9000) * env(s, (0, 0), (.04, .5), (.40, 1), (.44, 0), (s, 0)) * .45
    return oki(mix(s, (wood(.3, 520, 9171, .02) * .6, 0, .8), (metal(1.2, 1860, 9172, .34, 1.1, 7), .40, .30), (hoshi(1.2, NANA[5], 9173, .5), .40, .28)) + slide, 1.6, .22)[:n(s)]


@sound('yasha.nana.men', ja='白い面が、鳴る', en='The white mask rings', vol=.85, dist=30)
def _(k):
    s = 1.8
    cup = modes(s, [712, 1086, 1903, 2870], [.16, .11, .06, .03], [1, .6, .3, .15], 9180)
    return oki(cup * .8 + smack(s, 9181, 1600, 7000, .003) * .35 + mix(s, (hoshi(1.4, NANA[3], 9182, .8), .05, .20), (drop(.4, 380, 760, 0, .04), .42, .4)), 2.0, .26)[:n(s)]


@sound('yasha.nana.wareru', ja='面に、罅が走る', en='A crack runs through the mask', vol=1, dist=48)
def _(k):
    s = 2.6
    r = rng(9190)
    crack = mix(s, *[(smack(.12, 9191 + i, 1800, 11000, .0024) + modes(.12, float(r.uniform(1500, 3300)) * np.array([1, 1.7, 2.9]), [.022, .012, .006], [1, .5, .3], 9201 + i) * .7, t, g) for i, (t, g) in enumerate(((0, 1.2), (.035, .5), (.06, .9), (.11, .4), (.16, .6), (.27, .35), (.52, .5)))])
    fall = mix(s, (pocha(.6, 9210, 620, .5), .95, .7), (hoshi(1.4, NANA[6], 9211, .7), .02, .22), (tsurigane(2.4, 98, 9212, .9) * .5, .0, .5))
    return ma(oki(crack + fall, 2.4, .26)[:n(s)], .0)


@sound('yasha.nana.kagami', ja='水が鏡になる', en='The water turns to a mirror', vol=.95, dist=64)
def _(k):
    # 上へ滑る音と、下へ滑る音が、同じ所から同時に離れてゆく
    s = 3.2
    up = sine(glide(s, 587, 880, .7)) * env(s, (0, 0), (.25, .5), (1.2, .3), (s, 0))
    dn = sine(glide(s, 587, 392, .7)) * env(s, (0, 0), (.25, .5), (1.2, .3), (s, 0))
    return oki((up + dn) * .30 + bp(noise(s, 9220, .3), 900, 6500) * swell(s, .22, 2, 3) * .25 + mix(s, (hoshi(2.4, NANA[0] / 2, 9221, 1.2), .22, .4), (hoshi(2.0, NANA[3], 9222, 1.0), .30, .25)), 2.8, .34)[:n(s)]


@sound('yasha.nana.tokeru', ja='体が、水にほどける', en='A body melts into water', vol=.9, dist=32, var=2)
def _(k):
    s = 1.5
    g = grains(s, 90 * env(s, (0, .2), (.12, 1), (.7, .4), (s, 0)), 9230 + 5 * k, 300, 1700, (.008, .035), (.2, .9))
    return oki(shibuki(s, 9231 + 5 * k, .02, .7, .24) + g * .7 + sine(glide(s, 520, 120, .5)) * env(s, (0, 0), (.05, .4), (.6, .12), (s, 0)) * .5, 1.4, .24)[:n(s)]


@sound('yasha.nana.shizumu', ja='水の底へ、沈む', en='Sinking beneath the surface', vol=.95, dist=40)
def _(k):
    s = 1.6
    gul = sine(glide(s, 260, 64, .28)) * env(s, (0, 0), (.02, 1), (.5, .5), (1.1, .1), (s, 0))
    bub = mix(s, *[(drop(.25, 180 + 60 * i, 420 + 110 * i, 0, .035), .25 + .10 * i + .03 * (i % 3), .55 * .86 ** i) for i in range(9)])
    return oki(gul * .8 + bub + shibuki(s, 9241, 0, .7, .2), 1.6, .24)[:n(s)]


@sound('yasha.nana.deru', ja='水から、人の形が立つ', en='A figure rises out of the water', vol=.95, dist=40)
def _(k):
    s = 1.5
    return oki(shibuki(s, 9251, .12, 1.0, .30) + sine(glide(s, 90, 340, .5)) * env(s, (0, 0), (.14, .6), (.5, .2), (s, 0)) * .6 + mix(s, (hoshi(1.1, NANA[2], 9252, .5), .16, .22), (pocha(.5, 9253, 520), .62, .4)), 1.6, .24)[:n(s)]


@sound('yasha.nana.tomaru', ja='ぴたりと、止まる', en='Everything stops', vol=.95, dist=40)
def _(k):
    s = 1.4
    rush = tvf(noise(s, 9260, .2), 500, 5200) * env(s, (0, .1), (.13, 1), (.145, 0), (s, 0)) * .8
    return oki(rush + mix(s, (thump(.4, 210, 96, .015, .045), .15, 1.0), (hoshi(1.1, NANA[5], 9261, .55), .15, .35), (drop(.3, 620, 1250, 0, .02), .52, .45)), 1.8, .26)[:n(s)]


# ---------------------------------------------------------------- 星が消える・戻る

@sound('yasha.nana.kieru', ja='星がひとつ、消える', en='A star goes out', vol=1, dist=96)
def _(k):
    s = 2.6
    f = glide(s, NANA[3], NANA[3] * .5, .8)
    tone = (sine(f) + .5 * sine(f * 1.004) + .25 * sine(f * 2.76)) * env(s, (0, 0), (.004, 1), (.35, .55), (1.0, .16), (s, 0))
    close = lp(tone, 2600)
    return oki(close * .55 + thump(s, 120, 46, .06, .16) * .8 + mix(s, (bp(noise(.5, 9270), 300, 2200) * swell(.5, .15, 1, 2) * .5, .0, .7), (drop(.4, 700, 340, 0, .05), .30, .4)), 2.8, .32)[:n(s)]


@sound('yasha.nana.shiranu', ja='……それは、知らない', en='...That, he does not know', vol=1, dist=64)
def _(k):
    # 笛がひと声、下から上へ問う。星が戻る
    s = 2.4
    t = T(s)
    f = np.interp(t, [0, .10, .30, .55, .80, s], [560, 700, 880, 1150, 1244, 1244]) * (1 + .010 * np.sin(2 * np.pi * 5.6 * t) * np.clip((t - .4) / .3, 0, 1))
    a = env(s, (0, 0), (.05, .8), (.55, 1), (.95, .5), (1.25, 0), (s, 0))
    ph = 2 * np.pi * np.cumsum(f) / SR
    fue = (np.sin(ph) + .45 * np.sin(2.012 * ph) + .22 * np.sin(3 * ph)) * a * .45 + tvf(noise(s, 9280, .2), f * .9, np.clip(f * 4, 200, 12000)) * a * .5
    kira = mix(s, *[(hoshi(1.2, NANA[i], 9281 + i, .5), .62 + .075 * i, .16 + .02 * i) for i in range(7)])
    return oki(fue + kira, 2.4, .30)[:n(s)]


@sound('yasha.nana.modoru', ja='星が、ひとつずつ戻る', en='The stars come back, one by one', vol=1, dist=96)
def _(k):
    s = 4.2
    kira = mix(s, *[(hoshi(2.4, NANA[i], 9300 + 3 * i, 1.1), .10 + .16 * i, .32 + .04 * i) for i in range(7)])
    rise = tvf(noise(s, 9320, .4), 300 + 900 * T(s) / s, 1500 + 7000 * np.clip(T(s) / 1.3, 0, 1)) * env(s, (0, 0), (1.2, 1), (1.5, .3), (s, 0)) * .30
    return oki(kira + rise + mix(s, (modes(2.8, [146.8, 220, 293.7], [1.0, .8, .6], [1, .7, .5], 9321, bend=0), 1.24, .55)), 3.0, .34)[:n(s)]


@sound('yasha.nana.kirameki', ja='刃の先に、星が光る', en='A glint at the tip of the blade', vol=.85, dist=48)
def _(k):
    s = 1.3
    return oki(mix(s, (hoshi(1.1, NANA[5] * 2, 9330, .42), .03, .5), (hoshi(1.1, NANA[3] * 2, 9331, .35), .0, .3), (metal(.8, 3100, 9332, .12, 1.2, 6), .03, .16)), 1.6, .30)[:n(s)]


@sound('yasha.nana.noboru', ja='星が、昇る', en='A star climbs', vol=.95, dist=64)
def _(k):
    s = 1.8
    f = glide(s, 293.7, 1174.7, .30)
    line = (sine(f) + .35 * sine(f * 2.003)) * env(s, (0, 0), (.03, .5), (.42, .8), (.62, .16), (s, 0)) * .5
    return oki(line + shibuki(s, 9341, .0, .6, .16) + mix(s, (hoshi(1.2, NANA[5], 9342, .6), .42, .5), (thump(.4, 130, 60, .03, .08), .0, .8)), 2.0, .30)[:n(s)]


@sound('yasha.nana.furu', ja='星が落ちて、水が割れる', en='A star falls and splits the water', vol=1, dist=96, var=2)
def _(k):
    s = 2.6
    return oki(drive(thump(s, 210, 40, .05, .22, 2.6) * 1.4 + smack(s, 9350 + 9 * k, 500, 5600, .018) * 1.0, 1.5) + shibuki(s, 9351 + 9 * k, .01, 1.3, .42) + mix(s, (hoshi(1.9, NANA[(k * 3 + 1) % 7], 9352 + 9 * k, .9), .02, .45), (hoshi(1.9, NANA[(k * 3 + 4) % 7], 9354 + 9 * k, .8), .05, .30)), 2.2, .24)[:n(s)]


# ---------------------------------------------------------------- 映し返し

@sound('yasha.nana.utsushi', ja='癖が、水に写される', en='Your habit is copied in the water', vol=1, dist=48)
def _(k):
    s = 1.6
    back = hoshi(.8, NANA[2], 9360, .4)[::-1]
    return oki(mix(s, (back, 0, .6), (hoshi(1.0, NANA[2] * 1.002, 9361, .5), .78, .6), (smack(.2, 9362, 900, 5000, .008), .78, .5)) + bp(noise(s, 9363, .3), 600, 4800) * env(s, (0, 0), (.76, .7), (.80, .04), (s, 0)) * .5, 1.8, .26)[:n(s)]


@sound('yasha.nana.kunai', ja='水の苦無が飛ぶ', en='A knife of water flies', vol=.85, dist=36)
def _(k):
    s = .7
    return chikaku(whoosh(s, 9370, 900, 6800, .22, .4, .7, 2.4, 3) * 1.2 + hoshi(s, 2349, 9371, .10) * .25 + mix(s, (drop(.2, 700, 1500, 0, .014), .02, .5)), .8, .18)[:n(s)]


@sound('yasha.nana.mizukiri', ja='刃が水面を跳ねてゆく', en='A blade skips across the water', vol=.95, dist=48)
def _(k):
    s = 1.5
    T_ = (0, .20, .36, .48, .57, .64)
    return oki(mix(s, *[(pocha(.35, 9380 + 5 * i, 420 + 95 * i, 1.0) + hoshi(.35, NANA[min(6, i + 1)], 9381 + 5 * i, .10) * .3, t, .95 * .84 ** i) for i, t in enumerate(T_)]) + whoosh(s, 9399, 500, 3600, .22, .4, .6, 2, 3) * .6, 1.4, .22)[:n(s)]


@sound('yasha.nana.sakimawari', ja='もう、そこに居る', en='Already there', vol=.95, dist=40)
def _(k):
    s = 1.1
    return chikaku(mix(s, (pocha(.3, 9400, 360, .7), 0, .8), (whoosh(.4, 9401, 260, 2600, .7, .7, .4, 3, 5), .02, 1.1), (pocha(.4, 9402, 520, 1.0), .28, 1), (kinu(.5, 9403, .3), .28, .8), (hoshi(.7, NANA[4], 9404, .25), .28, .22)), 1.0, .20)[:n(s)]


@sound('yasha.nana.fumu', ja='水を踏み鳴らす', en='A stamp that shakes the water', vol=1, dist=64)
def _(k):
    s = 2.0
    ring = tvf(noise(s, 9410, .3), 260, 700 + 4200 * np.exp(-T(s) / .35)) * env(s, (0, 0), (.02, 1), (.8, .3), (s, 0)) * .8
    return oki(drive(thump(s, 150, 40, .045, .20, 2.6) * 1.5 + smack(s, 9411, 260, 3000, .022), 1.6) + ring + shibuki(s, 9412, .0, .7, .3), 1.8, .22)[:n(s)]


@sound('yasha.nana.hajikeru', ja='斬った体が、水になって弾ける', en='The body you cut bursts into water', vol=1, dist=48)
def _(k):
    s = 1.6
    return oki(smack(s, 9420, 400, 5200, .016) * 1.1 + shibuki(s, 9421, .0, 1.4, .34) + thump(s, 260, 80, .03, .07) * .8 + mix(s, (hoshi(1.2, NANA[6], 9423, .4), .01, .25)), 1.6, .24)[:n(s)]


@sound('yasha.nana.hashiru', ja='水の面を、駆け抜ける', en='A dash across the mirror', vol=1, dist=56)
def _(k):
    s = 1.5
    steps = mix(s, *[(pocha(.25, 9430 + 4 * i, 430 + 28 * i, .8), .05 * i, .5 + .07 * i) for i in range(8)])
    split = tvf(noise(s, 9465, .2), 700, 7600) * env(s, (0, 0), (.36, .5), (.42, 1), (.62, .3), (s, 0)) * .7
    return oki(steps + split + mix(s, (ha(.9, 9466, 2100, .10), .33, .9)), 1.6, .22)[:n(s)]


@sound('yasha.nana.kiriage', ja='足元の水から、刃が上がる', en='A blade rises from the water beneath you', vol=1, dist=56)
def _(k):
    s = 1.6
    return oki(shibuki(s, 9470, .03, 1.2, .36) + ha(s, 9472, 1900, .06, 1.1) + sine(glide(s, 130, 620, .16)) * env(s, (0, 0), (.02, .7), (.22, .3), (.5, 0), (s, 0)) * .5, 1.6, .22)[:n(s)]


@sound('yasha.nana.nami', ja='波が、逆さに返る', en='The wave turns back on you', vol=1, dist=64)
def _(k):
    s = 2.4
    roar = tvf(noise(s, 9480, .5), 90, 500 + 3800 * np.sin(np.clip(T(s) / 1.1, 0, 1) * np.pi) ** 2) * env(s, (0, 0), (.45, 1), (.9, .8), (1.7, .12), (s, 0))
    return oki(roar * 1.3 + shibuki(s, 9482, .62, 1.0, .5) + mix(s, (thump(1.0, 96, 36, .08, .26, 2.4), .60, 1.2)), 1.8, .22)[:n(s)]


@sound('yasha.nana.shio', ja='潮が、足をさらう', en='The tide takes your feet', vol=.95, dist=64)
def _(k):
    s = 2.4
    e = env(s, (0, 0), (.9, 1), (1.3, .5), (s, 0))
    return oki(tvf(noise(s, 9490, .5), 120, 900 + 2600 * e) * e * wobble(s, 6, .4, 9491) + grains(s, 60 * e, 9492, 500, 2600, (.006, .03), (.2, .8)) * .5 + sine(glide(s, 120, 58, 1.0)) * e * .5, 1.8, .22)[:n(s)]


@sound('yasha.nana.kaze', ja='風が、七つに割れて返る', en='The wind returns in seven blades', vol=.95, dist=56)
def _(k):
    s = 1.2
    return oki(whoosh(s, 9500, 500, 5200, .18, .5, .6, 2.6, 2.8) * 1.3 + whoosh(s, 9501, 1400, 9000, .15, .3, .8, 3.4, 4) * .6 + hoshi(s, NANA[4], 9502, .20) * .16, 1.4, .20)[:n(s)]


@sound('yasha.nana.kiba', ja='土が、牙になって返る', en='The earth returns as fangs', vol=1, dist=56)
def _(k):
    s = 1.4
    return oki(drive(thump(s, 170, 48, .04, .13, 2.4) * 1.3 + grains(s, 160 * hit(s, .004, .16), 9510, 240, 2400, (.004, .022), (.2, 1)) * 1.1, 1.6) + smack(s, 9511, 400, 3400, .020) * .8 + shibuki(s, 9512, .03, .5, .2), 1.2, .18)[:n(s)]


@sound('yasha.nana.hi', ja='火が、水から噴き返る', en='Fire erupts back out of the water', vol=1, dist=64)
def _(k):
    s = 2.0
    e = env(s, (0, 0), (.05, 1), (.6, .6), (s, 0))
    return oki(bp(noise(s, 9520, .7), 80, 700) * e * wobble(s, 11, .5, 9521) * 1.5 + tvf(noise(s, 9522, .3), 500, 1200 + 3600 * e) * e * .6 + grains(s, 120 * e, 9523, 1400, 6800, (.0008, .006), (.2, 1)) * .6 + thump(s, 130, 46, .05, .16) * 1.0 + tvf(noise(s, 9524), 3000, 9000) * env(s, (0, 1), (.3, .1), (s, 0)) * .25, 1.4, .18)[:n(s)]


@sound('yasha.nana.rai', ja='雷が、水を伝って返る', en='Lightning returns through the water', vol=1, dist=72)
def _(k):
    s = 1.6
    r = rng(9530)
    c = mix(s, *[(smack(.09, 9531 + i, 1500, 12000, .0022), float(t), float(g)) for i, (t, g) in enumerate(zip(np.sort(r.uniform(0, .22, 16)), r.uniform(.3, 1.1, 16)))])
    return oki(c * 1.1 + smack(s, 9550, 700, 9000, .012) * 1.2 + thump(s, 180, 44, .04, .16) * 1.0 + bp(saw(np.full(n(s), 100.0), seed=3), 600, 6000) * env(s, (0, 0), (.03, 1), (.35, .2), (.6, 0), (s, 0)) * .25, 1.6, .20)[:n(s)]


# ---------------------------------------------------------------- 印返し

@sound('yasha.nana.in', ja='名無が、印を結び返す', en='He answers your sign with his own', vol=.85, dist=32)
def _(k):
    s = .8
    return chikaku(smack(s, 9560, 300, 2200, .014) * .6 + kinu(s, 9561, .12, k=.4) + hoshi(s, NANA[0], 9562, .22) * .45 + drop(s, 420, 840, .01, .02) * .4, 1.0, .20)[:n(s)]


@sound('yasha.nana.in_keshi', ja='術が、ほどけて消える', en='Your jutsu unravels', vol=.95, dist=48)
def _(k):
    s = 1.9
    x = mix(s, *[(hoshi(.8, NANA[6 - i], 9570 + 2 * i, .26), .05 * i + .012 * i * i, .40 * .9 ** i) for i in range(7)])
    return oki(x + tvf(noise(s, 9590, .2), 400, 6500 * np.exp(-T(s) / .5) + 500) * env(s, (0, .8), (.6, .3), (s, 0)) * .45, 2.0, .28)[:n(s)]


@sound('yasha.nana.kaesu', ja='呑んだ術を、返す', en='What the water drank, it gives back', vol=1, dist=64)
def _(k):
    s = 2.0
    suck = tvf(noise(s, 9600, .4), 150, 400 + 4200 * np.clip(T(s) / .55, 0, 1) ** 2) * env(s, (0, 0), (.52, 1), (.55, 0), (s, 0)) * .9
    x = suck + mix(s, (drive(thump(1.0, 190, 42, .04, .18, 2.6), 1.6), .60, 1.3), (shibuki(1.2, 9602, 0, 1.0, .3), .60, 1), (hoshi(1.2, NANA[3], 9603, .5), .60, .4))
    return oki(x, 1.8, .22)[:n(s)]


# ---------------------------------------------------------------- 北辰の段

@sound('yasha.nana.hiraku', ja='夜の衣が、開く', en='The robe of night opens', vol=1, dist=128)
def _(k):
    # 六柱目が立つ。七つの星が鳴り揃い、遠い鐘がひとつ
    s = 6.0
    kira = mix(s, *[(hoshi(3.4, NANA[i] * (1 if i < 4 else 1), 9610 + 3 * i, 1.6), .30 + .20 * i, .24 + .03 * i) for i in range(7)])
    cloth = tvf(noise(s, 9635, .5), 90, 500 + 1900 * swell(s, .33, 2, 2)) * swell(s, .33, 2.2, 2.0) * wobble(s, 5, .5, 9636) * 1.0
    bell_ = mix(s, (tsurigane(4.0, 73.4, 9637, 1.6), 1.95, .9), (thump(1.4, 92, 32, .08, .34, 2.4), 1.95, 1.2))
    return fade(oki(kira + cloth + bell_, 3.2, .34)[:n(s)], .001, 1.0)


@sound('yasha.nana.yoru', ja='夜の袖が、降ってくる', en='A sleeve of night comes down', vol=1, dist=72)
def _(k):
    s = 2.4
    e = env(s, (0, 0), (.45, 1), (.62, .9), (1.0, .2), (s, 0))
    flap = tvf(noise(s, 9640, .5), 70, 300 + 1700 * e) * e * wobble(s, 9, .55, 9641)
    return oki(flap * 1.5 + mix(s, (drive(thump(1.2, 120, 34, .06, .26, 2.6), 1.5), .56, 1.3), *[(hoshi(1.2, NANA[(3 * i) % 7] * 2, 9642 + i, .35), .58 + .06 * i, .14) for i in range(6)]), 2.0, .24)[:n(s)]


@sound('yasha.nana.ama_kaesu', ja='空が、逆へ回りだす', en='The sky begins to turn the other way', vol=1, dist=128)
def _(k):
    s = 3.6
    t = T(s)
    stop = env(s, (0, .6), (.9, 1), (1.05, .05), (1.25, .05), (2.0, .9), (s, 0))
    f = np.interp(t, [0, .95, 1.15, 2.0, s], [1.0, .62, .60, 1.10, 1.0])
    star = sum(sine(np.full(n(s), q) * f) * g for q, g in ((293.7, .5), (440, .35), (587.3, .3), (880, .16)))
    return oki(star * stop * .5 + yoruno(s, 9660, 50, 320, 1.6) * stop + mix(s, (tsurigane(2.6, 110, 9661, 1.1), 1.02, .6), (thump(1.0, 110, 40, .06, .2), 1.02, 1.0)), 2.8, .30)[:n(s)]


@sound('yasha.nana.tachi_mae', ja='太刀筋が、星の間に張られる', en='The cut is drawn between two stars', vol=.9, dist=64)
def _(k):
    # 当たる 14 tick 前。細い線が張り詰めて、切れる寸前で止む
    s = 1.0
    t = T(s)
    f = NANA[3] * 2 * (1 + .06 * np.clip(t / .6, 0, 1) ** 2)
    line = (sine(f) + .5 * sine(f * 1.007)) * env(s, (0, 0), (.02, .35), (.58, 1), (.62, 0), (s, 0)) * .35
    return oki(line + tvf(noise(s, 9670, .1), 3000, 11000) * env(s, (0, 0), (.58, .5), (.61, 0), (s, 0)) * .3 + mix(s, (hoshi(.8, NANA[0], 9671, .3), .0, .35)), 1.6, .26)[:n(s)]


@sound('yasha.nana.tachi', ja='北斗の一太刀', en='One cut of the Seven', vol=1, dist=96)
def _(k):
    s = 1.9
    return oki(ha(s, 9680, 2600, .03, 1.3) + drive(thump(s, 230, 52, .03, .12, 2.6) * 1.2 + smack(s, 9682, 900, 8200, .010) * 1.1, 1.6) + shibuki(s, 9683, .05, .8, .3) + mix(s, (hoshi(1.6, NANA[5], 9684, .6), .02, .35), (hoshi(1.6, NANA[2], 9685, .5), .02, .25)), 2.0, .24)[:n(s)]
