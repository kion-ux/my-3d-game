"""木遁。素材は「生きた木」: 幹の軋み(きし)、裂ける枝(めり)、葉ずれ(はずれ)、空洞の木(こん)"""
from band import koto_note, odaiko, chudo, shaku_line, suzu, rim, shime, kane
from dsp import *
from scipy import signal
from nksound import sound
from parts import bell, drop, koto, paper, smack, thump, whoosh, wood


def one(x):
    """粒や軋みの重なりを、だいたい ±1 にそろえる（外れた数粒は気にしない）"""
    return x / (np.percentile(np.abs(x), 99.7) + 1e-6) * .7


def kishi(s, seed, rate, base=300, tau=.018, jit=.35, amp=1.0):
    """幹が軋む: 繊維が引っ掛かっては滑る。一回ごとの滑りが木の胴を短く叩く。rate=毎秒の滑り(数値か線)"""
    m = n(s)
    r = rng(seed)
    f = np.broadcast_to(np.asarray(rate, float), (m,)) * (1 + jit * (wobble(s, 23, 1, seed + 1) - .5) * 2)
    p = np.floor(np.cumsum(np.maximum(0, f)) / SR)
    at = np.nonzero(np.diff(p, prepend=0) > 0)[0]
    x = np.zeros(m)
    x[at] = r.uniform(.35, 1, len(at)) * np.where(r.random(len(at)) < .5, 1, -1)
    ir = modes(.12, base * np.array([1, 1.93, 2.71, 4.2, 6.3]), tau * np.array([1, .72, .5, .32, .2]), [1, .85, .62, .36, .20], seed) + bp(noise(.12, seed + 2), 900, 5200) * np.exp(-T(.12) / .003) * .5
    return one(signal.fftconvolve(x, ir)[:m]) * amp


def meri(s, seed, rate, lo=260, hi=2600, amp=1.0):
    """繊維が裂ける: 太く短い粒"""
    return one(grains(s, rate, seed, lo, hi, (.003, .022), (.25, 1), 5)) * amp


def hazure(s, seed, k, lo=1100, hi=5200):
    """葉ずれ。k=量の線(0..1)"""
    k = np.broadcast_to(np.asarray(k, float), (n(s),))
    return (bp(noise(s, seed, .4), lo, hi) * wobble(s, 17, .75, seed + 1) * .8 + grains(s, 60 + 900 * k, seed + 2, lo * 1.4, hi * 1.3, (.0008, .006), (.15, .9), 4) * .45) * k


def tsuchi(s, seed, rate, amp=1.0):
    """土くれがこぼれる"""
    return one(lp(grains(s, rate, seed, 180, 1900, (.002, .016), (.15, 1), 4), 2600)) * amp


def kon(s, base, seed, tau=.07):
    """中の空いた木を打つ"""
    return wood(s, base, seed, tau) + modes(s, [base * .5, base * 1.49], [tau * 1.6, tau], [.8, .35], seed + 1)


# ---------------------------------------------------------------- 四季・大樹海

@sound('mokuton.daijukai.tane', ja='種がひと粒、土に落ちる', en='A single seed falls to the earth', dist=48)
def _(k):
    s = 3.4
    palm = bp(noise(.5, 7000, .3), 500, 2600) * swell(.5, .5, 1.5, 1.5) * .22
    # 落ちた所から、水琴窟の輪が三つ
    ring = [(bell(f, 1.8, 7001 + i, t), .70 + .16 * i, a) for i, (f, t, a) in enumerate(((1174.7, .55, .50), (880.0, .6, .42), (1318.5, .7, .34)))]
    dry = mix(s, (palm, .02, 1), (thump(.4, 300, 150, .02, .05), .70, .8), (smack(.2, 7004, 700, 3600, .006, 2), .70, .55), (drop(.3, 520, 940, 0, .05), .71, .5), *ring)
    return reverb(dry, 2.4, .34, lo=420, hi=5200, pre=.03)[:n(s)]


@sound('mokuton.daijukai.nebashiri', ja='根が地の下を走る', en='Roots race beneath the ground', dist=110)
def _(k):
    s = 2.2
    t = T(s)
    up = env(s, (0, .35), (.03, .45), (.40, 1), (.75, .55), (s, 0), curve=1.3)
    dig = bp(noise(s, 7010, .3), 420, 2400) * wobble(s, 26, .8, 7011) * up * 1.8
    burst = mix(s, (hp(odaiko(1), 90), .40, .34), (drive(bp(noise(.8, 7012, .4), 300, 3000) * hit(.8, .001, .10) * 2, 2.2), .40, 1.1))
    crumbs = env(s, (0, .1), (.38, .5), (.42, 1), (.9, .35), (s, 0), curve=1.3)
    return drive(dig * .8 + meri(s, 7013, np.interp(t, [0, .38, .44, 1.2, s], [20, 190, 260, 50, 0]), 240, 2400, .6) * crumbs + kishi(s, 7014, np.interp(t, [0, .4, s], [38, 150, 60]), 420, amp=.6) * up + tsuchi(s, 7015, np.interp(t, [0, .4, .8, s], [60, 700, 320, 10]), .6) * crumbs + burst * 1.3, 1.2)


@sound('mokuton.daijukai.haru', ja='大木が天へ伸びあがる', en='A great tree surges into the sky', dist=128)
def _(k):
    s = 2.7
    t = T(s)
    # 三度の息
    y = np.zeros(n(s))
    for i, (at, f, a) in enumerate(((0, 175, .8), (.27, 220, .9), (.56, 294, 1.1))):
        L = 1.3
        tt = T(L)
        e = env(L, (0, 0), (.02, 1), (.22, .5), (L * .8, .12), (L, 0), curve=1.4)
        y += mix(s, (kishi(L, 7020 + i, np.interp(tt, [0, .35, L], [44 + 14 * i, 170 + 50 * i, 80]), f, amp=.8) * e + meri(L, 7024 + i, np.interp(tt, [0, .2, L], [150, 90, 0]), 300, 2800, .6) * e ** 1.6 + bp(noise(L, 7027 + i, .6), 170, 760) * e * .5, at, a * .8), (odaiko(i), at, 1.0 + .15 * i))
    # 梢へ駆け上がる節
    song = [(koto_note(f, 1.6), .06 + .105 * i, .30 + .045 * i) for i, f in enumerate((146.8, 196.0, 220.0, 293.7, 329.6, 392.0, 440.0, 587.3, 659.3, 784.0))]
    air = whoosh(1.7, 7030, 260, 2600, .62, .7, .5) * .5
    return drive(y * .8 + mix(s, *song) + mix(s, (air, 0, .7)), 1.1)


@sound('mokuton.daijukai.hana', ja='森じゅうの桜がひと息に開く', en='Every cherry tree blooms in one breath', dist=128)
def _(k):
    s = 4.2
    t = T(s)
    puff = drive(bp(noise(s, 7040, .5), 260, 2800) * env(s, (0, 0), (.05, 1), (.35, .35), (1.4, 0), (s, 0), curve=1.5) * 1.6, 1.6)
    fall = hazure(s, 7042, env(s, (0, 0), (.08, 1), (.9, .55), (2.6, .28), (s, 0)), 900, 3600) * .75
    chord = [(koto_note(f, 2.6), .02 + .022 * i, a) for i, (f, a) in enumerate(((146.8, .5), (220.0, .42), (293.7, .42), (440.0, .36), (587.3, .32), (698.5, .28), (880.0, .24)))]
    bells = [(suzu(i % 3), .10 + .085 * i + .02 * (i % 3), .17 * .88 ** i) for i in range(14)]
    dry = mix(s, (puff, 0, 1.3), (fall, 0, 1), (odaiko(0), 0, .8), *chord, *bells)
    return reverb(dry, 1.8, .22, lo=300, hi=5200)[:n(s)]


def semi(s, seed, f, rate, e):
    """蝉: 細い腹の膜が速く鳴り、うねりでひと節を作る"""
    a = .5 + .5 * np.sin(2 * np.pi * np.cumsum(np.broadcast_to(np.asarray(rate, float), (n(s),))) / SR)
    x = sine(f * (1 + .004 * wobble(s, 40, 1, seed)), s) * .6 + sine(f * 1.013, s) * .4 + bp(noise(s, seed + 1), f * .82, f * 1.25) * 1.5
    return x * (.12 + .88 * a ** 1.6) * e


@sound('mokuton.daijukai.natsu', ja='蝉しぐれが森を満たす', en='Cicada song fills the forest', dist=110)
def _(k):
    s = 2.6
    t = T(s)
    # みーん、みんみんみん、みー / 奥でじりじり / 遠くにかなかな
    min_ = env(s, (0, 0), (.10, .9), (.52, 1), (.60, .25), (.66, .9), (.80, .25), (.86, .9), (1.00, .25), (1.06, .9), (1.20, .3), (1.30, 1), (1.9, .6), (2.3, 0), (s, 0))
    y = semi(s, 7050, 3950, 92, min_) * .36 + semi(s, 7052, 4850, 58, env(s, (0, 0), (.3, .7), (1.8, .9), (2.4, 0), (s, 0))) * .16
    kana = mix(s, *[(sine(glide(.10, 4300 - 45 * i, 3500 - 40 * i)) * swell(.10, .3, 1, 1.4) * (.30 - .017 * i), .62 + .118 * i * (1 - .018 * i), 1) for i in range(14)])
    leaf = hazure(s, 7056, env(s, (0, .2), (.3, .8), (1.3, .5), (2.0, .7), (s, 0)), 700, 3600) * .75
    trunk = kishi(s, 7058, np.interp(t, [0, .5, 1.2, s], [70, 34, 22, 14]), 165, .03) * env(s, (0, 1), (.7, .4), (1.4, 0), (s, 0)) * .5
    swellin = whoosh(.9, 7060, 220, 1500, .35, .9, .3) * .7
    return drive(mix(s, (y, 0, 1), (kana, 0, .8), (leaf, 0, 1), (trunk, 0, 1), (swellin, 0, .8), (chudo(0), .10, .6)), 1.0)


@sound('mokuton.daijukai.idaku', ja='根が敵を抱き上げる', en='Roots lift the foe in their embrace', dist=96)
def _(k):
    s = 2.6
    t = T(s)
    pops = []
    for i in range(9):
        L = .7
        pops.append((drive(sine(glide(L, 190 - 6 * i, 66, .06)) * hit(L, .0014, .08) + bp(noise(L, 7070 + i, .5), 260, 2600) * hit(L, .001, .05) * 1.2, 2), .02 + .043 * i + .012 * (i % 2), .62 - .03 * i))
    wind = env(s, (0, 0), (.25, .6), (.62, 1), (1.4, .8), (2.1, .25), (s, 0))
    pull = kishi(s, 7080, np.interp(t, [0, .5, 1.3, 1.8, s], [40, 130, 210, 90, 30]), 215, .024, amp=.7) * wind + kishi(s, 7083, np.interp(t, [0, 1.0, s], [22, 74, 30]), 118, .034) * wind * .5
    return drive(mix(s, *pops) * 1.3 + pull * .8 + meri(s, 7086, 40 * wind, 260, 2200, .5) * wind + tsuchi(s, 7088, np.interp(t, [0, .3, 1.2, s], [500, 620, 160, 0]), .5) * env(s, (0, 1), (.6, .8), (1.6, 0), (s, 0)), 1.05)


@sound('mokuton.daijukai.aki', ja='秋風が森を燃えたたせる', en='The autumn wind sets the forest ablaze', dist=128)
def _(k):
    s = 3.4
    t = T(s)
    c = np.interp(t, [0, .35, .9, 1.9, s], [500, 2900, 2100, 1300, 600])
    gust = tvf(noise(s, 7090, .5), c * .28, c, slope=16, res=7) * env(s, (0, 0), (.10, .5), (.38, 1), (1.3, .6), (2.4, .28), (s, 0), curve=1.2) * 1.8
    dry = hazure(s, 7092, env(s, (0, 0), (.15, .4), (.5, 1), (1.5, .75), (2.6, .35), (s, 0)), 1900, 6400) * 1.0
    fue = shaku_line([(0, 'A4', 1.1, 'm'), (1.1, 'Bb4', .5, 's'), (1.6, 'A4', 1.6, 'v')], .62)
    return drive(mix(s, (gust, 0, .8), (dry, 0, .7), (reverb(fue, 1.4, .3)[:n(s - .08)], .08, .60), (odaiko(2), .06, 1.0)), 1.0)


@sound('mokuton.daijukai.yaiba', ja='紅葉が斬り抜ける', en='Crimson leaves cut past', var=3, dist=64)
def _(k):
    s = .75
    edge = tvf(noise(s, 7100 + k, .1), np.interp(T(s), [0, .06, .2, s], [700, 1500, 900, 500]), np.interp(T(s), [0, .06, .2, s], [2200, 4200, 2600, 1400]), slope=20, res=9) * env(s, (0, 0), (.004, 1), (.10, .55), (.24, 0), (s, 0), curve=1.4) * 2.4
    slap = drive(bp(noise(s, 7110 + k, .4), 340, 1500) * hit(s, .001, .035) * 1.8, 2)
    leafs = hazure(s, 7120 + k * 4, env(s, (0, .2), (.06, 1), (.4, .3), (s, 0)), 1100, 3400) * .45
    return edge * .9 + slap * .8 + leafs + modes(s, (620 + 70 * k) * np.array([1, 2.3, 3.7]), [.03, .02, .01], [.35, .2, .1], k)


@sound('mokuton.daijukai.fuyu', ja='音が消え、雪が降りだす', en='All falls silent, and snow begins', dist=110)
def _(k):
    s = 3.6
    t = T(s)
    # 風が吸い込まれて途切れ、最後の一葉が落ち、遠い鉦がひとつ
    cut = tvf(noise(s, 7130, .5), 300, np.interp(t, [0, .22, s], [700, 3200, 3200]), slope=18) * env(s, (0, .15), (.20, .9), (.215, 0), (s, 0)) * .9
    rin = bell(622.3, 3.0, 7131, 1.5) * .50 + bell(1244.5, 3.0, 7132, .8) * .16
    last = hazure(.3, 7134, swell(.3, .4, 1, 1), 1600, 5000) * .5
    hush = bp(noise(s, 7136, .2), 2600, 7200) * wobble(s, 5, .6, 7137) * env(s, (0, 0), (.4, 0), (1.1, .09), (2.8, .06), (s, 0))
    return reverb(mix(s, (cut, 0, 1), (rin, .27, 1), (last, .62, 1), (hush, 0, 1), (kon(.5, 340, 7138), .27, .35)), 2.6, .36, lo=400, hi=4600, pre=.03)[:n(s)]


@sound('mokuton.daijukai.kishimi', ja='根の芽が音を立てて閉じる', en='The bud of roots snaps shut', dist=128, dens=2.6)
def _(k):
    s = 4.4
    t = T(s)
    bite = drive(sine(glide(1.4, 170, 46, .10)) * hit(1.4, .0012, .30) * 1.8 + bp(noise(1.4, 7140, .5), 220, 2200) * hit(1.4, .0008, .07) * 2.0, 2.4)
    # 九本の幹が、ずれながら噛み合う
    teeth = [(kon(.9, 210 + 47 * ((i * 5) % 9), 7142 + i, .09), .045 + .011 * i + .02 * (i > 5), .55) for i in range(9)]
    grind = kishi(s, 7155, np.interp(t, [0, .05, .4, 1.1, s], [220, 170, 60, 14, 4]), 150, .032, amp=1.2) * env(s, (0, .4), (.05, 1), (.6, .5), (1.6, .2), (2.4, 0), (s, 0))
    crack = meri(s, 7157, np.interp(t, [0, .04, .3, 1.0, s], [500, 420, 90, 12, 0]), 380, 4200, 1.0)
    snow = lp(grains(s, np.interp(t, [0, .5, .9, 2.0, s], [0, 60, 300, 140, 0]), 7159, 600, 3800, (.0008, .006), (.1, .6), 4), 3400) * .8 + bp(noise(s, 7160, .6), 300, 1500) * env(s, (0, 0), (.6, 0), (.95, .30), (1.5, .10), (2.4, 0), (s, 0))
    dry = mix(s, (bite, .048, 1.4), (rim(1), .048, 1.3), (odaiko(0), .048, 1.2), *teeth, (grind, 0, .9), (crack, .045, 1), (snow, 0, .8), (odaiko(1), .30, .40))
    return reverb(drive(dry, 1.5), 2.2, .20, lo=200, hi=3600)[:n(s)]


@sound('mokuton.daijukai.kaeru', ja='森が土へ還っていく', en='The forest returns to the soil', dist=110)
def _(k):
    s = 3.6
    t = T(s)
    e = env(s, (0, 0), (.12, .8), (.7, 1), (1.7, .6), (s, 0), curve=1.2)
    sand = tvf(noise(s, 7170, .4), 280, np.interp(t, [0, .6, s], [900, 2400, 500]), slope=15) * wobble(s, 19, .6, 7171) * e * .7
    fall = kishi(s, 7172, np.interp(t, [0, .3, 1.8, s], [90, 60, 16, 4]), 190, .03) * e * .5 + meri(s, 7174, np.interp(t, [0, .4, 2.0, s], [120, 160, 40, 0]), 220, 1800, .5) * e
    thuds = [(thump(.6, 150 - 8 * i, 64, .05, .10), .30 + .27 * i + .05 * (i % 2), .34 - .03 * i) for i in range(7)]
    tail = [(koto_note(f, 2.0), .5 + .36 * i, .26 - .02 * i) for i, f in enumerate((587.3, 440.0, 392.0, 293.7, 220.0, 146.8))]
    return drive(mix(s, (sand, 0, 1), (fall, 0, 1), (tsuchi(s, 7176, np.interp(t, [0, .5, 2, s], [200, 700, 300, 10])) * e, 0, .6), *thuds, *tail), 1.0)


@sound('mokuton.daijukai.me', ja='小さな芽がひとつ、顔を出す', en='One small sprout looks out', dist=32)
def _(k):
    s = 2.6
    pon = drop(.4, 360, 760, 0, .06) * .9 + kon(.4, 520, 7180, .04) * .5
    push = tsuchi(.35, 7181, 260) * swell(.35, .8, 1.4, 1)
    dry = mix(s, (push, 0, .5), (pon, .28, 1), (koto(587.3, 2.0, 7182), .34, .34), (koto(880.0, 2.0, 7183), .56, .26), (bell(1760, 1.4, 7184, .4), .58, .14))
    return reverb(dry, 1.6, .28, lo=400, hi=5200)[:n(s)]


# ---------------------------------------------------------------- 樹獅子・青嵐

def fue(notes, spb, trill=0):
    """篠笛: 尺八より細く、息の多い高い節。打ち指のかわりに細かく揺れる"""
    y = shaku_line(notes, spb)
    m = len(y)
    t = np.arange(m) / SR
    return bp(y, 520, 7200) * (1 + trill * .35 * np.sin(2 * np.pi * 11.5 * t))


def ha_oto(s, seed, base=560, tau=.045):
    """木の歯が噛み合う: 硬い木どうしの乾いた一打と、大きな頭の空洞の鳴り"""
    return kon(s, base, seed, tau) * .9 + wood(s, base * 1.52, seed + 1, tau * .6) * .7 + bp(noise(s, seed + 2), 1400, 6000) * hit(s, .0004, .006) * 1.1 + modes(s, [base * .36, base * .55], [.09, .07], [.8, .5], seed + 3)


@sound('mokuton.jujishi_aoarashi.hayashi', ja='笛と太鼓が獅子を呼ぶ', en='Flute and drums call the lion', dist=96, dens=2.6)
def _(k):
    s = 4.6
    b = .125
    # テン テケ テン / 三度の噛みへ畳みかけ、見得の前でぴたりと止む
    hits = []
    beat = 'x.x.xx.xx.xxx.xxx.xxxxx.'
    for i, ch in enumerate(beat):
        if ch == 'x': hits.append((shime(i % 3), .02 + i * b, .34 + .12 * (i % 4 == 0) + .006 * i))
    for i, at in enumerate((0, .25, .80, 1.0, 1.25, 1.5, 1.75, 2.0, 2.25, 2.5)):
        hits.append((chudo(i % 3), at + .005, .62 if at in (.25, 1.5, 2.0, 2.5) else .40))
    for i, at in enumerate((.5, 1.0, 1.5, 1.75, 2.0, 2.25, 2.5)):
        hits.append((kane(0), at, .13))
    mel = fue([(0, 'A5', .7, 'm'), (.7, 'B5', .3, ''), (1.0, 'D6', .55, ''), (1.55, 'B5', .25, ''), (1.8, 'D6', .2, ''), (2.0, 'E6', .75, 's'), (2.75, 'D6', .25, ''), (3.0, 'E6', .25, ''), (3.25, 'G6', .5, 's'), (3.75, 'E6', .25, ''), (4.0, 'D6', .25, ''), (4.25, 'E6', .25, ''), (4.5, 'A6', .9, 's')], .5, .35)
    dry = mix(s, (mel, .10, .60), *hits)
    dry *= env(s, (0, 1), (2.92, 1), (3.02, .25), (3.2, .12), (s, 0))
    return reverb(dry, 1.3, .18, lo=300, hi=5600)[:n(s)]


@sound('mokuton.jujishi_aoarashi.deru', ja='木彫りの獅子が地を割って躍り出る', en='A carved lion bursts from the earth', dist=110, dens=2.4)
def _(k):
    s = 1.9
    t = T(s)
    blast = drive(bp(noise(s, 7201, .5), 240, 2600) * env(s, (0, 0), (.003, 1), (.10, .55), (.5, .12), (1.0, 0), (s, 0), curve=1.4) * 2.2, 2.2)
    rise = kishi(s, 7203, np.interp(t, [0, .12, .5, 1.0, s], [90, 260, 150, 40, 0]), 300, .02, amp=.8) * env(s, (0, .5), (.1, 1), (.7, .5), (1.2, 0), (s, 0))
    leaf = hazure(s, 7205, env(s, (0, .2), (.12, 1), (.6, .6), (1.3, .1), (s, 0)), 900, 4200) * .8
    # 顎が鳴り、鈴が跳ねる
    jaw = [(ha_oto(.4, 7207 + 4 * i, 470 + 30 * i), .16 + .10 * i, .42 + .06 * i) for i in range(4)]
    bells = [(suzu(i % 3), .10 + .09 * i, .24) for i in range(7)]
    return drive(mix(s, (blast, 0, .9), (hp(odaiko(1), 80), 0, .7), (rise, 0, .8), (leaf, 0, .9), (tsuchi(s, 7206, np.interp(t, [0, .1, .6, s], [900, 600, 160, 0]), .7), 0, .8), *jaw, *bells), 1.1)


@sound('mokuton.jujishi_aoarashi.yaku', ja='獅子が頭をそっと噛む', en='The lion gently bites away misfortune', dist=28)
def _(k):
    s = 1.5
    bells = [(suzu(i % 3), .04 + .07 * i, .34 * .84 ** i) for i in range(8)]
    dry = mix(s, (ha_oto(.5, 7221, 430, .06), 0, .85), (ha_oto(.4, 7226, 520, .04), .13, .35), (hazure(.8, 7224, swell(.8, .2, 1, 1.6), 1500, 5200), .02, .45), *bells, (bell(1174.7, 1.2, 7228, .5), .06, .20))
    return reverb(dry, 1.2, .20, lo=400, hi=5600)[:n(s)]


@sound('mokuton.jujishi_aoarashi.kamu', ja='木の歯が打ち鳴らされる', en='Wooden jaws clack shut', var=3, dist=96, dens=2.4)
def _(k):
    s = 1.0
    t = T(s)
    crunch = meri(s, 7240 + k, np.interp(t, [0, .05, .25, s], [700, 380, 60, 0]), 500, 4200, .8) * env(s, (0, 1), (.2, .5), (.5, 0), (s, 0))
    body = drive(sine(glide(.5, 260, 92, .05)) * hit(.5, .0012, .09) * 1.2 + bp(noise(.5, 7244 + k, .4), 300, 2600) * hit(.5, .0008, .035) * 1.6, 2)
    clack = ha_oto(.6, 7250 + 5 * k, 500 + 40 * k)
    return drive(mix(s, (clack, 0, 1.25), (ha_oto(.4, 7270 + 5 * k, 610 + 40 * k, .03), .115, .50), (body, 0, .8), (crunch, .004, .75), (rim(k), 0, .7), (hazure(.7, 7290 + k * 3, swell(.7, .12, 1, 1.8), 1100, 4600), .02, .5), (suzu(k), .03, .30)), 1.2)


@sound('mokuton.jujishi_aoarashi.kakeru', ja='青葉の幕がざわめき駆ける', en='A mantle of leaves rushes by', loop=True, dist=40, vol=.8)
def _(k):
    s = 2.0
    t = T(s)
    beat = .55 + .45 * np.abs(np.sin(np.pi * 6 * t))
    feet = grains(s, 26, 7300, 260, 1500, (.004, .030), (.3, 1), 4)
    return loop(drive(hazure(s, 7302, .75 * beat, 900, 4400) * 1.1 + lp(feet, 1800) * .8 + kishi(s, 7304, 34, 380, .02, amp=.25) + bp(noise(s, 7306, .5), 300, 1300) * beat * .35, 1.2), .4)


@sound('mokuton.jujishi_aoarashi.mie', ja='獅子が見得を切る', en='The lion strikes its pose', dist=110, dens=2.6)
def _(k):
    s = 1.9
    # 附け打ち「バッ・タリ」に大太鼓。余韻に笛が一筋
    tsuke = lambda i, a: (mix(.35, (ha_oto(.35, 7320 + 5 * i, 900, .02), 0, .6), (rim(i), 0, .9)), a)
    a, b, c = tsuke(0, 0), tsuke(1, .10), tsuke(2, .20)
    dry = mix(s, (a[0], a[1], .8), (b[0], b[1], 1.3), (hp(odaiko(0), 95), .10, .55), (hp(chudo(1), 110), .10, .5), (ha_oto(.6, 7340, 460), .10, 1.0), (suzu(0), .12, .3), (suzu(2), .18, .22), (fue([(0, 'A6', 1.4, 'v')], .62, .2), .26, .26))
    return reverb(drive(dry, 1.3), 1.4, .20, lo=260, hi=5200)[:n(s)]


@sound('mokuton.jujishi_aoarashi.chiru', ja='獅子が青葉の嵐になって散る', en='The lion scatters into a storm of leaves', dist=110, dens=2.4)
def _(k):
    s = 3.2
    t = T(s)
    c = np.interp(t, [0, .25, .8, 1.8, s], [900, 3400, 2300, 1300, 700])
    gust = tvf(noise(s, 7360, .4), c * .30, c, slope=16, res=7) * env(s, (0, .1), (.06, .8), (.25, 1), (1.0, .55), (2.2, .16), (s, 0), curve=1.2) * 1.7
    leaf = hazure(s, 7362, env(s, (0, .4), (.05, 1), (.7, .9), (1.6, .5), (2.6, .14), (s, 0)), 1100, 5200) * 1.1
    pop = drive(bp(noise(.6, 7364, .4), 320, 3200) * hit(.6, .001, .06) * 1.8, 2)
    chips = [(wood(.3, 420 + 90 * ((i * 5) % 7), 7366 + i, .03), .02 + .05 * i + .02 * (i % 3), .34 - .03 * i) for i in range(9)]
    tail = fue([(0, 'E6', .5, 's'), (.5, 'D6', .4, ''), (.9, 'B5', .4, ''), (1.3, 'A5', 1.7, 'v')], .55, .25)
    dry = mix(s, (gust, 0, .85), (leaf, 0, .85), (pop, 0, 1), (hp(odaiko(2), 80), 0, .5), *chips, (tail, .30, .30), *[(suzu(i % 3), .05 + .11 * i, .22 * .8 ** i) for i in range(7)])
    return reverb(drive(dry, 1.1), 1.4, .14, lo=300, hi=5400)[:n(s)]


# ---------------------------------------------------------------- 蔓縛り

def shinari(s, seed, rate, amp=1.0):
    """青い蔓のしなり: 水気のある細い繊維がこすれる"""
    return one(bp(kishi(s, seed, rate, 620, .010, .5), 420, 3400) + bp(noise(s, seed + 5, .4), 900, 3200) * wobble(s, 29, .8, seed + 6) * .35) * amp


@sound('mokuton.tsurushibari.nobiru', ja='蔓が節ごとに伸びあがる', en='Vines climb knot by knot', dist=40)
def _(k):
    s = .9
    t = T(s)
    # 節をひとつ伸ばすたびに、こまかく鳴る。だんだん高く詰まる
    fushi = [(kon(.25, 330 * 1.13 ** i, 7400 + 7 * i, .022), .02 + .085 * i - .003 * i * i, .55 + .05 * i) for i in range(6)]
    run = shinari(s, 7450, np.interp(t, [0, .1, .5, s], [60, 150, 210, 20]), .55) * env(s, (0, .8), (.45, 1), (s, 0))
    return drive(mix(s, (thump(.3, 240, 130, .02, .05), 0, .6), (tsuchi(.5, 7460, 240), 0, .45), (run, 0, .9), (hazure(s, 7470, swell(s, .5, 1.2, 1.4), 1300, 4800), 0, .45), *fushi), 1.2)


@sound('mokuton.tsurushibari.shimeru', ja='蔓が巻きついて締まる', en='Vines coil and tighten', var=2, dist=40)
def _(k):
    s = .95
    t = T(s)
    # 三巻き。最後のひと巻きで、ぎゅっと締まる
    muchi = [(bp(noise(.16, 7500 + 10 * k + i, .3), 700, 3400) * hit(.16, .002, .035), .07 * i, .55 + .12 * i) for i in range(3)]
    gyu = shinari(.8, 7520 + k, np.interp(T(.8), [0, .12, .4, .8], [170, 90, 34, 8]), .9) * env(.8, (0, .2), (.05, 1), (.35, .6), (.8, 0))
    body = sine(glide(.4, 210 - 15 * k, 120, .05)) * hit(.4, .0015, .075)
    return drive(mix(s, *muchi, (body, .14, .9), (gyu, .12, 1.0), (kon(.4, 410 + 30 * k, 7530 + k, .04), .14, .7), (hazure(.7, 7540 + k, swell(.7, .1, 1, 2), 1200, 4600), .10, .5)), 1.3)


@sound('mokuton.tsurushibari.suu', ja='蔓が力を吸いあげる', en='The vine drinks deep', var=2, dist=28)
def _(k):
    s = .7
    # 茎の中を水がのぼる「こくり」。二つの喉が半拍ずれて鳴る
    koku = lambda f, seed: sine(glide(.22, f, f * 1.9, .07)) * env(.22, (0, 0), (.012, 1), (.08, .7), (.22, 0)) + bp(noise(.22, seed, .3), 500, 1800) * hit(.22, .004, .03) * .3
    return drive(mix(s, (koku(250 + 20 * k, 7600 + k), 0, 1.0), (koku(330 + 20 * k, 7604 + k), .12, .7), (drop(.3, 480, 820, 0, .05), .20, .4), (shinari(.5, 7610 + k, 40, .5) * env(.5, (0, 1), (.5, 0)), 0, .45), (hazure(.5, 7620 + k, swell(.5, .2, 1, 1.6)), .05, .25)), 1.2)


@sound('mokuton.tsurushibari.kareru', ja='朝顔が開き、蔓が枯れ落ちる', en='The blooms open and the vine withers', dist=36)
def _(k):
    s = 1.8
    t = T(s)
    # ぽん、ぽんと花が開き、乾いた茎がほどける
    pon = [(mix(.8, (sine(glide(.12, 520 * r, 760 * r, .02)) * hit(.12, .002, .03), 0, 1), (bell(1046.5 * r, .8, 7700 + i, .3), 0, .22)), .07 * i, .7) for i, r in enumerate((1, 1.125, 1.333, 1.5, 1.688))]
    dry = grains(s, 90 * np.interp(t, [0, .3, .7, s], [0, .4, 1, .05]), 7720, 700, 4200, (.002, .012), (.15, .9), 4)
    return reverb(mix(s, *pon, (one(dry), 0, .55), (hazure(s, 7730, np.interp(t, [0, .35, .7, s], [0, .3, .7, 0]), 1600, 5200), 0, .45), (kon(.3, 300, 7740, .03), .72, .4)), 1.0, .16, lo=300, hi=5600)[:n(s)]


# ---------------------------------------------------------------- 樹槍

@sound('mokuton.jusou.nobiru', ja='枝が裂けるように突き出す', en='Branches tear forth as spears', dist=64, dens=2.4)
def _(k):
    s = 1.1
    t = T(s)
    burst = drive(sine(glide(.5, 330, 105, .045)) * hit(.5, .0012, .10) + bp(noise(.5, 7800, .4), 350, 2800) * hit(.5, .0008, .05) * 1.3, 2)
    # 七本が、ばらばらと伸びきる
    hon = [(kon(.3, 280 + 47 * i, 7810 + 5 * i, .03) + meri(.3, 7850 + i, 500, 500, 3600, .6) * env(.3, (0, 1), (.3, 0)), .008 + .016 * i, .6) for i in range(7)]
    kishimi = kishi(s, 7870, np.interp(t, [0, .1, .4, s], [260, 120, 30, 6]), 340, .022, amp=.8) * env(s, (0, 1), (.4, .6), (s, 0))
    return drive(mix(s, (burst, 0, 1.1), *hon, (kishimi, .01, .8), (whoosh(.4, 600, 3000, 7880), 0, .5), (hazure(.8, 7890, swell(.8, .15, 1, 1.8)), .04, .4)), 1.3)


@sound('mokuton.jusou.tsuranuku', ja='枝の槍が貫く', en='A wooden spear drives home', var=2, dist=48)
def _(k):
    s = .7
    hit1 = drive(sine(glide(.4, 300 - 20 * k, 118, .035)) * hit(.4, .001, .07) * 1.2 + bp(noise(.4, 7900 + k, .4), 400, 3000) * hit(.4, .0006, .03) * 1.4, 2)
    return drive(mix(s, (hit1, 0, 1.0), (kon(.5, 390 + 35 * k, 7910 + k, .05), 0, 1.0), (meri(.35, 7920 + k, np.interp(T(.35), [0, .1, .35], [700, 260, 0]), 500, 3800, .8), .003, .7), (shinari(.5, 7930 + k, 60, .5) * env(.5, (0, 1), (.5, 0)), .05, .5)), 1.3)


@sound('mokuton.jusou.mebuku', ja='枝いっぱいに若葉が芽吹く', en='Young leaves break out along the branches', dist=40)
def _(k):
    s = 1.0
    t = T(s)
    puchi = grains(s, np.interp(t, [0, .06, .3, s], [40, 110, 60, 0]), 7950, 900, 3600, (.003, .012), (.2, 1), 5)
    ne = [(koto(f, .8, 7960 + i), .02 + .035 * i, .34) for i, f in enumerate((587.3, 698.5, 880.0, 1174.7))]
    return mix(s, (one(puchi), 0, .7), (hazure(s, 7970, swell(s, .25, .8, 1.6), 1200, 5000), 0, .8), (kishi(s, 7980, 26, 420, .02, amp=.3), 0, .45), *ne)


@sound('mokuton.jusou.kudaku', ja='枝が内側から弾けて砕ける', en='The branches burst apart from within', dist=64, dens=2.4)
def _(k):
    s = 1.4
    t = T(s)
    crack = drive(sine(glide(.5, 280, 88, .05)) * hit(.5, .001, .10) * 1.1 + bp(noise(.5, 8000, .4), 300, 3400) * hit(.5, .0006, .045) * 1.6, 2.2)
    bari = [(kon(.35, 250 + 61 * ((i * 3) % 7), 8010 + 5 * i, .035), .012 + .022 * i, .55 - .03 * i) for i in range(8)]
    chips = meri(s, 8060, np.interp(t, [0, .06, .35, s], [900, 420, 90, 0]), 420, 4600, .9)
    ochiru = [(kon(.2, 420 + 80 * (i % 4), 8080 + 3 * i, .02), .42 + .09 * i + .02 * (i % 3), .30 - .03 * i) for i in range(7)]
    return drive(mix(s, (crack, 0, 1.15), *bari, (chips, .002, .8), *ochiru, (hazure(1.2, 8110, swell(1.2, .2, 1, 1.6), 1200, 4800), .06, .6)), 1.3)


# ---------------------------------------------------------------- 種子爆弾

@sound('mokuton.shushi_bakudan.nageru', ja='種が三つ放たれる', en='Three seeds are cast', dist=32)
def _(k):
    s = .6
    # 袖のひと振りと、三つの種が指を離れる乾いた粒、羽の唸り
    tane = [(kon(.14, 760 + 120 * i, 8200 + 5 * i, .012), .035 * i, 1.0) for i in range(3)]
    hane = bp(noise(.5, 8220, .3), 700, 2800) * (.5 + .5 * np.sin(2 * np.pi * 34 * T(.5))) * swell(.5, .15, 1, 1.6)
    return drive(mix(s, (whoosh(.35, 500, 2600, 8230), 0, .9), *tane, (hane, .05, .5)), 1.2)


@sound('mokuton.shushi_bakudan.sasaru', ja='種が根を張る', en='A seed takes root', var=2, dist=28)
def _(k):
    s = .5
    return drive(mix(s, (thump(.3, 300 - 20 * k, 160, .015, .05), 0, .9), (kon(.3, 520 + 60 * k, 8300 + k, .025), 0, .9), (shinari(.4, 8310 + k, np.interp(T(.4), [0, .1, .4], [160, 80, 10]), .7) * env(.4, (0, 1), (.4, 0)), .02, .8), (tsuchi(.3, 8320 + k, 300), .004, .4)), 1.2)


@sound('mokuton.shushi_bakudan.sodatsu', ja='つぼみがふくらんでいく', en='A bud swells', dist=28)
def _(k):
    s = 1.55
    t = T(s)
    # 三度しゃくり上げるたびに、喉のような音が高くなる。終わりに張りつめる
    gulp = [(sine(glide(.26, f, f * 1.7, .08)) * env(.26, (0, 0), (.02, 1), (.12, .6), (.26, 0)) + bp(noise(.26, 8400 + i, .3), 600, 2000) * hit(.26, .006, .04) * .3, w, .55 + .12 * i) for i, (f, w) in enumerate(((240, .50), (300, .75), (380, 1.0)))]
    nobi = shinari(s, 8410, np.interp(t, [0, .2, 1.0, s], [120, 60, 70, 190]), .5) * np.interp(t, [0, .05, .9, 1.45, s], [0, .7, .45, 1, 0])
    hari = sine(np.interp(t, [0, 1.0, s], [420, 430, 760])) * np.interp(t, [0, 1.0, 1.48, s], [0, 0, .30, 0])
    return drive(mix(s, *gulp, (nobi, 0, .9), (hari, 0, .7), (hazure(s, 8420, .5 * swell(s, .7, 1.2, 1), 1300, 4600), 0, .4)), 1.2)


@sound('mokuton.shushi_bakudan.hajiku', ja='大輪の花が弾ける', en='A great blossom bursts', var=3, dist=64, dens=2.4)
def _(k):
    s = 1.3
    pon = drive(sine(glide(.5, 420 - 25 * k, 104, .055)) * hit(.5, .0015, .12) * 1.2 + bp(noise(.5, 8500 + k, .4), 300, 2400) * hit(.5, .0008, .05) * 1.1, 1.8)
    # 花びらの一枚一枚が千切れる、紙のような音
    hira = [(bp(noise(.12, 8510 + 7 * k + i, .3), 900, 3800) * hit(.12, .001, .02), .02 + .028 * i, .5 - .05 * i) for i in range(7)]
    kafun = bp(noise(1.1, 8540 + k, .4), 700, 3400) * swell(1.1, .06, 1, 2.2)
    ne = [(bell(f * 2 ** (k / 12 * 2), .9, 8550 + k * 5 + i, .35), .03 + .03 * i, .20) for i, f in enumerate((880.0, 1108.7, 1318.5))]
    return drive(mix(s, (pon, 0, 1.2), *hira, (kafun, .01, .75), (meri(.4, 8560 + k, np.interp(T(.4), [0, .08, .4], [500, 200, 0]), 500, 3600, .7), 0, .5), *ne), 1.25)


# ---------------------------------------------------------------- 木人（鉈彫り）

@sound('mokuton.mokujin.maruta', ja='丸太が地を割って立つ', en='A log rises out of the ground', dist=64, dens=2.4)
def _(k):
    s = 1.0
    t = T(s)
    nobiru = kishi(s, 8600, np.interp(t, [0, .1, .42, s], [26, 60, 30, 4]), 190, .030) * np.interp(t, [0, .03, .40, .55, s], [0, 1, .8, .2, 0])
    todome = (kon(.5, 176, 8610, .07), .43, 1.0)
    return drive(mix(s, (tsuchi(.8, 8620, 520), 0, 1.0), (thump(.4, 210, 96, .03, .08), 0, .8), (nobiru, .02, .9), todome, (kon(.4, 262, 8611, .05), .435, .5), (hazure(.7, 8630, swell(.7, .25, 1, 1.6)), .1, .45)), 1.3)


@sound('mokuton.mokujin.katsu', ja='見えない鉈が丸太を割る', en='An unseen hatchet splits the log', var=3, dist=64, dens=2.4)
def _(k):
    s = .95
    # 刃が入る乾いた一打、繊維が走って裂け、割れた板が倒れて響く
    ha = bp(noise(.2, 8700 + k, .3), 1500, 4600) * hit(.2, .0005, .012) * 1.3
    uchi = drive(sine(glide(.3, 420, 190, .02)) * hit(.3, .0008, .05) * 1.2, 1.6)
    sake = meri(.4, 8710 + k, np.interp(T(.4), [0, .04, .2, .4], [1100, 700, 160, 0]), 420, 3600, .9)
    ita = [(kon(.35, f, 8720 + k + i, .045), w, a) for i, (f, w, a) in enumerate(((236 + 14 * k, .43, .55), (318 - 11 * k, .50, .38), (277, .58, .22)))]
    return drive(mix(s, (ha, 0, .9), (uchi, 0, 1.1), (kon(.6, 356 + 18 * k, 8730 + k, .085), 0, 1.15), (kon(.4, 742 + 26 * k, 8740 + k, .035), .002, .5), (sake, .008, .75), *ita), 1.35)


@sound('mokuton.mokujin.okiru', ja='木像が胸を張る', en='The wooden guardian squares its chest', dist=48)
def _(k):
    s = 1.0
    t = T(s)
    # 節々が順に鳴り、拳が打ち合わさる
    fushi = [(kon(.22, 300 + 46 * i, 8800 + i, .026), .055 * i, 1.0 - .11 * i) for i in range(5)]
    kis = kishi(s, 8810, np.interp(t, [0, .12, .35, s], [34, 70, 20, 0]), 240, .024) * np.interp(t, [0, .04, .3, .45, s], [0, 1, .7, 0, 0])
    kobushi = [(kon(.45, 214, 8820, .065), .55, 1.2), (kon(.4, 322, 8821, .05), .553, .8), (smack(.2, 8822), .55, .4)]
    return drive(mix(s, *fushi, (kis, 0, .7), *kobushi), 1.3)


@sound('mokuton.mokujin.naguru', ja='年輪の拳が打つ', en='A wooden fist lands', var=3, dist=48)
def _(k):
    s = .6
    return drive(mix(s, (whoosh(.22, 500, 2400, 8900 + k), 0, .4), (drive(sine(glide(.35, 330 - 14 * k, 122, .035)) * hit(.35, .001, .07), 2), .01, 1.0), (kon(.5, 246 + 22 * k, 8910 + k, .06), .01, 1.1), (kon(.3, 520 + 30 * k, 8920 + k, .025), .012, .6), (meri(.25, 8930 + k, np.interp(T(.25), [0, .06, .25], [420, 120, 0]), 500, 3200, .6), .014, .45)), 1.4)


@sound('mokuton.mokujin.furu', ja='両の拳が大地を打つ', en='Both wooden fists pound the ground', var=2, dist=64, dens=2.4)
def _(k):
    s = .95
    return drive(mix(s, (drive(sine(glide(.5, 260, 84, .05)) * hit(.5, .001, .11), 2), 0, 1.0), (kon(.6, 188 + 16 * k, 8950 + k, .08), 0, 1.1), (kon(.4, 401, 8960 + k, .035), .004, .6), (tsuchi(.7, 8970 + k, 560), .004, .95), (meri(.4, 8980 + k, np.interp(T(.4), [0, .08, .4], [420, 120, 0]), 400, 3000, .7), .01, .45)), 1.35)


@sound('mokuton.mokujin.tate', ja='木像が両手を広げて守る', en='The guardian throws its arms wide', dist=56)
def _(k):
    s = 1.2
    t = T(s)
    # 年輪が一つずつひらく: 拍子木のように間が詰まる
    wa = [(kon(.3, 262 * 2 ** (p / 12), 9000 + i, .040), .015 + w, .62) for i, (p, w) in enumerate(((0, 0), (3, .07), (5, .13), (7, .18), (10, .22), (12, .25)))]
    fuku = kishi(s, 9010, np.interp(t, [0, .2, .5, s], [70, 34, 10, 0]), 260, .022) * np.interp(t, [0, .03, .35, .8, s], [0, 1, .5, .1, 0])
    return drive(mix(s, (thump(.4, 230, 104, .03, .08), 0, .9), (tsuchi(.4, 9020, 360), 0, .5), *wa, (fuku, 0, .6), (hazure(.8, 9030, swell(.8, .15, 1, 1.6)), .03, .4)), 1.3)


@sound('mokuton.mokujin.kezure', ja='木肌が削れ落ちる', en='A slab of wood is shorn away', var=2, dist=40)
def _(k):
    s = .8
    ochi = [(kon(.22, 400 + 70 * (i % 3) + 20 * k, 9100 + i + 7 * k, .022), .30 + .10 * i + .03 * (i % 2), .42 - .08 * i) for i in range(4)]
    return drive(mix(s, (meri(.4, 9110 + k, np.interp(T(.4), [0, .05, .4], [900, 380, 0]), 420, 3800, .9), 0, .95), (kon(.4, 288 + 22 * k, 9120 + k, .045), 0, .9), *ochi), 1.3)


@sound('mokuton.mokujin.ashi', ja='木の足が踏む', en='Wooden feet tread', var=4, dist=24)
def _(k):
    s = .32
    return drive(mix(s, (kon(.28, 196 + 13 * k, 9200 + k, .035), 0, 1.0), (kon(.16, 430 + 21 * k, 9210 + k, .014), .012, .35), (tsuchi(.2, 9220 + k, 260), 0, .45)), 1.2)


@sound('mokuton.mokujin.ne', ja='木像が根を張る', en='The guardian puts down roots', dist=64)
def _(k):
    s = 2.0
    t = T(s)
    hau = shinari(s, 9300, np.interp(t, [0, .1, .5, 1.2, s], [40, 150, 90, 24, 0]), .7) * np.interp(t, [0, .05, .5, 1.3, s], [0, 1, .8, .25, 0])
    kis = kishi(s, 9310, np.interp(t, [0, .3, 1.0, s], [46, 30, 12, 2]), 170, .032) * np.interp(t, [0, .06, .6, 1.5, s], [0, .9, .6, .3, 0])
    return drive(mix(s, (thump(.4, 220, 98, .03, .08), 0, .9), (tsuchi(1.0, 9320, 480), 0, .7), (kis, 0, .8), (hau, .06, .8), *[(kon(.3, 232 - 16 * i, 9330 + i, .05), .10 + .16 * i, .5 - .07 * i) for i in range(5)], (hazure(1.6, 9340, .8 * swell(1.6, .3, 1, 1.8)), .2, .4)), 1.3)


@sound('mokuton.mokujin.futaba', ja='木像の頭に双葉がひらく', en='Two leaves open on the guardian’s head', dist=32)
def _(k):
    s = 1.5
    pon = (sine(glide(.2, 520, 880, .03)) * env(.2, (0, 0), (.008, 1), (.2, 0)), 0, .5)
    ne = [(koto(f, 1.1, 9400 + i), .05 + .13 * i, .5) for i, f in enumerate((587.3, 880.0, 784.0, 1174.7))]
    return mix(s, pon, *ne, (bell(1760.0, 1.0, 9410, .3), .45, .12))


# ---------------------------------------------------------------- 木霊の癒し

@sound('mokuton.kodama.te', ja='手を打って森に呼びかける', en='Two claps call to the forest', var=2, dist=40)
def _(k):
    s = .6
    r = rng(9500 + k)
    pan = bp(noise(.12, 9500 + k, .2), 700, 3600) * hit(.12, .0006, .016) * 1.4 + bp(noise(.12, 9505 + k, .3), 500, 1400) * hit(.12, .0008, .03)
    return drive(mix(s, (drive(pan * 2.4, 2), 0, 1.2), *[(bp(pan, 600, 2600 - 500 * i), .07 + .085 * i + .01 * r.random(), .22 / (i + 1)) for i in range(3)]), 1.2)


@sound('mokuton.kodama.kon', ja='木霊が小枝の手を打つ', en='A kodama taps its wooden hands', var=3, dist=32)
def _(k):
    # 木琴ほど甘くない、乾いた拍子木。高さは鳴らす側が決める
    s = .55
    return mix(s, (kon(.5, 523.3, 9600 + k, .060), 0, 1.0), (kon(.3, 1318.5, 9610 + k, .022), 0, .35), (sine(np.full(n(.5), 523.3)) * hit(.5, .001, .09), 0, .30), (bp(noise(.03, 9620 + k, .3), 1400, 4200) * hit(.03, .0005, .004), 0, .5))


@sound('mokuton.kodama.mori', ja='土がもこりと動く', en='The soil stirs', var=3, dist=20)
def _(k):
    s = .5
    return drive(mix(s, (tsuchi(.45, 9700 + 3 * k, 420), 0, 1.0), (shinari(.35, 9710 + k, np.interp(T(.35), [0, .1, .35], [70, 40, 6]), .5) * env(.35, (0, 1), (.35, 0)), .02, .5)), 1.2)


@sound('mokuton.kodama.pon', ja='木霊がぽんと跳ね出る', en='A kodama pops up', var=3, dist=28)
def _(k):
    s = .5
    pon = sine(glide(.22, 330 + 14 * k, 720 + 30 * k, .035)) * env(.22, (0, 0), (.004, 1), (.05, .6), (.22, 0))
    return mix(s, (pon, 0, .9), (kon(.3, 440, 9750 + k, .035), 0, .6), (hazure(.35, 9760 + k, swell(.35, .05, 1, 1.8)), .01, .4), (kon(.2, 300, 9770 + k, .025), .34, .35))


@sound('mokuton.kodama.iyasu', ja='傷に若葉が触れる', en='Young leaves touch the wound', var=2, dist=20)
def _(k):
    s = .9
    ne = [(koto(f * (1 if k == 0 else 1.1225), .8, 9800 + i + 5 * k), .05 * i, .5) for i, f in enumerate((784.0, 1174.7))]
    return mix(s, *ne, (hazure(.6, 9810 + k, swell(.6, .12, 1, 1.8), 1400, 5200), 0, .45))


@sound('mokuton.kodama.musubi', ja='木霊がそろって打つ', en='The kodama strike as one', dist=48)
def _(k):
    s = 1.8
    wa = [(kon(.6, f, 9850 + i, .070), .006 * i, .55) for i, f in enumerate((392.0, 523.3, 587.3, 698.5, 784.0, 1046.5))]
    ne = [(koto(f, 1.5, 9870 + i), .04 + .05 * i, .30) for i, f in enumerate((523.3, 784.0, 1046.5, 1174.7))]
    return mix(s, *wa, *ne, (hazure(1.4, 9880, .8 * swell(1.4, .2, 1, 1.8)), .03, .45), (bell(2093.0, 1.2, 9890, .3), .12, .08))


# ---------------------------------------------------------------- 竹林槍

def take(s, f, seed, tau=.045):
    """竹の筒を打つ: 高く乾いて、節のあいだの息がひとつ鳴る"""
    return modes(s, np.array([1, 2.76, 5.4, 8.9]) * f, np.array([1, .55, .3, .18]) * tau, [1, .55, .32, .18], seed) + sine(np.full(n(s), f * .98)) * hit(s, .0008, tau * 1.5) * .7 + bp(noise(s, seed + 1, .3), 1200, 6000) * hit(s, .0004, .003) * .5


@sound('mokuton.chikurinsou.tsuku', ja='竹が一斉に突き出す', en='Bamboo spears burst from the ground', dist=80)
def _(k):
    s = 1.3
    r = rng(12000)
    fushi = [(take(.25, 330 * 2 ** (i / 15 * 1.6) * r.uniform(.94, 1.06), 12010 + i, .034), .015 + .016 * i + .004 * r.random(), .30 + .30 * (i % 3 == 0)) for i in range(16)]
    nobi = bp(noise(.42, 12050, .3), 500, 3600) * env(.42, (0, 0), (.02, .5), (.16, 1), (.42, 0))
    return drive(mix(s, (thump(.4, 190, 82, .03, .09), 0, 1.5), (tsuchi(.8, 12060, np.interp(T(.8), [0, .1, .8], [900, 420, 0])), 0, .7), (nobi, .01, .7), *fushi, (hazure(1.0, 12070, swell(1.0, .28, 1, 1.6)), .2, .55), (meri(.3, 12080, 420, 500, 3600), .0, .35)), 1.3)


@sound('mokuton.chikurinsou.sasaru', ja='穂先が貫く', en='A bamboo spear drives through', var=2, dist=40)
def _(k):
    s = .5
    return drive(mix(s, (thump(.25, 260, 110, .012, .05), 0, .42), (bp(noise(.10, 12100 + k, .2), 1400, 6500) * hit(.10, .0008, .022), 0, 1.5), (take(.4, 520 + 40 * k, 12110 + k, .05), .01, .5)), 1.4)


@sound('mokuton.chikurinsou.sasa', ja='笹の葉がそよぐ', en='Bamboo leaves whisper', var=3, dist=40)
def _(k):
    s = 2.2
    e = env(s, (0, .1), (.12, .6), (.35 + .1 * k, 1), (.9, .55), (1.25 + .1 * k, .8), (s, 0))
    r = rng(12200 + k)
    return mix(s, (hazure(s, 12210 + 5 * k, e, 1800, 7200), 0, .8), *[(take(.3, r.uniform(380, 620), 12220 + 7 * k + i, .05), r.uniform(.3, 1.6), .12) for i in range(3)])


@sound('mokuton.chikurinsou.kiru', ja='一筋の線が竹林を渡る', en='A single line passes through the bamboo', dist=80)
def _(k):
    s = .9
    m = n(s)
    f = np.interp(T(s), [0, .05, .22, s], [2600, 6200, 3000, 1600])
    su = bp(noise(s, 12300, 0), 2200, 9000) * env(s, (0, 0), (.012, 1), (.10, .45), (.32, 0), (s, 0))
    rei = sine(f[:m] * .5) * env(s, (0, 0), (.02, .3), (.14, .12), (.5, 0), (s, 0))
    r = rng(12310)
    tan = [(take(.12, r.uniform(900, 1500), 12320 + i, .012), .02 + .012 * i, .28) for i in range(10)]
    return mix(s, (su, 0, 1.0), (rei, 0, .35), *tan, (bell(3136.0, .7, 12330, .3), .10, .10))


@sound('mokuton.chikurinsou.kuzure', ja='竹がからからと崩れる', en='The bamboo clatters down', dist=72)
def _(k):
    s = 1.9
    r = rng(12400)
    at = np.sort(r.beta(1.3, 3.2, 26) * 1.45)
    kara = [(take(.45, r.uniform(300, 760), 12410 + i, r.uniform(.03, .07)), float(a), r.uniform(.25, .7) * (1 - .45 * a)) for i, a in enumerate(at)]
    return drive(mix(s, *kara, (take(.4, 430, 12405, .06), 0, .9), (thump(.35, 170, 80, .02, .07), 0, 1.0), (thump(.3, 180, 90, .02, .05), .2, .35), (tsuchi(.7, 12450, 500), .02, .4), (hazure(1.5, 12460, swell(1.5, .12, 1, 2.0)), 0, .55)), 1.25)


# ---------------------------------------------------------------- 合歓の帳

@sound('mokuton.nemu_tobari.nobiru', ja='合歓の木が枝をひらく', en='A silk tree spreads its branches', dist=64)
def _(k):
    s = 1.7
    nobi = kishi(s, 13000, np.interp(T(s), [0, .3, .7, 1.2, s], [38, 60, 34, 14, 2]), 260, .024) * env(s, (0, .2), (.05, .7), (.5, .9), (1.2, .3), (s, 0))
    hone = [(kon(.25, 300 * 2 ** (i / 8), 13010 + i, .035), .55 + .055 * i, .55) for i in range(7)]
    return drive(mix(s, (thump(.4, 170, 84, .02, .07), 0, .8), (tsuchi(.8, 13030, 520), 0, .55), (nobi, 0, .7), *hone, (hazure(1.3, 13040, swell(1.3, .7, 1, 1.4)), .35, .6)), 1.2)


@sound('mokuton.nemu_tobari.saku', ja='薄紅の花が一斉に咲く', en='Pink blossoms open all at once', dist=56)
def _(k):
    s = 1.9
    r = rng(13100)
    pon = [(sine(glide(.14, 620 * 2 ** r.uniform(-.3, .7), 1100 * 2 ** r.uniform(-.2, .5), .02)) * env(.14, (0, 0), (.004, 1), (.14, 0)), .012 * i, .20) for i in range(12)]
    ne = [(koto(f, 1.7, 13120 + i), .03 + .045 * i, .42) for i, f in enumerate((440.0, 523.3, 659.3, 698.5, 987.8, 1318.5))]
    return mix(s, *pon, *ne, (hazure(1.0, 13140, swell(1.0, .08, 1, 1.8), 1800, 7000), 0, .6))


@sound('mokuton.nemu_tobari.kane', ja='夕暮れの鐘が一つ鳴る', en='A single evening bell tolls', dist=96)
def _(k):
    # 撞木の当たり、うなりのある胴鳴り、長い送り
    s = 4.2
    t = T(s)
    f = 233.1
    dou = sum(a * np.sin(2 * np.pi * f * m * t + p) * np.exp(-t / d) for m, a, d, p in ((1, .75, 1.7, 0), (1.007, .6, 1.6, .7), (2.02, .9, 1.1, .2), (2.035, .55, 1.0, 1.1), (2.98, .6, .65, .5), (4.12, .42, .42, 1.6), (5.43, .30, .26, .3), (6.8, .2, .16, 2.0)))
    ate = bp(noise(.09, 13200, .3), 300, 2200) * hit(.09, .001, .018)
    return mix(s, (dou * np.minimum(1, t / .0025) * np.interp(t, [0, 3.2, s], [1, .8, 0]), 0, .5), (ate, 0, .7), (kon(.2, 420, 13210, .03), 0, .4))


@sound('mokuton.nemu_tobari.tojiru', ja='羽の葉が対になって閉じる', en='Feathered leaves fold together in pairs', var=3, dist=28)
def _(k):
    s = .5
    r = rng(13300 + k)
    pata = [(bp(noise(.05, 13310 + 9 * k + i, .3), 1500, 5200) * hit(.05, .0015, .007), .045 * i + .012 * r.random(), .8 - .13 * i) for i in range(5)]
    return mix(s, *pata, (hazure(.45, 13340 + k, swell(.45, .1, 1, 1.8), 1500, 5600), 0, .5), (koto((784.0, 659.3, 587.3)[k], .45, 13350 + k), .02, .12))


@sound('mokuton.nemu_tobari.nemuru', ja='まぶたが落ちる', en='Eyelids fall', dist=28)
def _(k):
    s = 1.2
    iki = bp(noise(.9, 13400, .5), 350, 1500) * env(.9, (0, 0), (.22, .8), (.5, .3), (.9, 0))
    return mix(s, (koto(659.3, .9, 13410), 0, .5), (koto(523.3, .9, 13411), .14, .45), (koto(392.0, 1.0, 13412), .30, .40), (iki, .12, .35), (bp(noise(.06, 13420, .3), 1300, 4600) * hit(.06, .0015, .009), .02, .5))


@sound('mokuton.nemu_tobari.moeru', ja='花の糸を火が走る', en='Fire races along the silken threads', dist=72)
def _(k):
    s = 2.0
    t = T(s)
    go = bp(noise(s, 13500, .4), 220, 1800) * env(s, (0, .2), (.06, .8), (.5, 1), (1.1, .5), (s, 0)) * (.75 + .25 * wobble(s, 11, .8, 13501))
    chi = one(grains(s, np.interp(t, [0, .1, 1.0, s], [120, 420, 200, 0]), 13510, 1800, 8200, (.0008, .006), (.15, 1), 4)) * .8
    return drive(mix(s, (go, 0, 1.1), (chi, 0, .7), (bp(noise(.3, 13520, .2), 500, 4200) * env(.3, (0, 0), (.03, 1), (.3, 0)), 0, .7)), 1.3)


# ---------------------------------------------------------------- 桜花結界

@sound('mokuton.ouka_kekkai.nobiru', ja='枝垂れ桜が一気に立ち上がる', en='A weeping cherry surges upward', dist=88)
def _(k):
    s = 2.0
    t = T(s)
    ne = shinari(s, 14000, np.interp(t, [0, .15, .6, 1.2, s], [60, 150, 90, 30, 0]), .7) * np.interp(t, [0, .05, .6, 1.4, s], [0, 1, .8, .2, 0])
    miki = kishi(s, 14010, np.interp(t, [0, .3, .8, s], [30, 64, 26, 2]), 190, .03) * np.interp(t, [0, .06, .8, 1.5, s], [.2, 1, .6, .2, 0])
    fuku = bp(noise(s, 14020, .3), 400, 3400) * env(s, (0, 0), (.10, .5), (.55, 1), (1.0, .5), (s, 0))
    return drive(mix(s, (thump(.5, 170, 72, .03, .10), 0, 1.0), (tsuchi(1.1, 14030, 700), 0, .6), (ne, 0, .7), (miki, 0, .7), (fuku, .05, .55), (hazure(1.3, 14040, swell(1.3, .55, 1, 1.5)), .55, .7)), 1.3)


@sound('mokuton.ouka_kekkai.saku', ja='花の簾が満開になる', en='The blossom curtain bursts into full bloom', dist=80)
def _(k):
    s = 3.0
    f = (293.7, 311.1, 440.0, 587.3, 622.3, 880.0, 1174.7)
    ne = [(koto(q, 2.4, 14100 + i), .02 + .07 * i, .48 - .02 * i) for i, q in enumerate(f)]
    return mix(s, *ne, (hazure(1.6, 14120, swell(1.6, .22, 1, 1.8), 1700, 7600), 0, .75), (bell(1244.5, 2.0, 14130, .3), .5, .10), (sine(glide(.3, 260, 520, .06)) * env(.3, (0, 0), (.03, .7), (.3, 0)), 0, .4))


@sound('mokuton.ouka_kekkai.mau', ja='花の簾が風に鳴る', en='The curtain of blossoms sways', dist=40)
def _(k):
    s = 2.4
    return mix(s, (hazure(s, 14200, env(s, (0, .1), (.15, .5), (.6, 1), (1.2, .6), (1.6, .8), (s, 0)), 1500, 6000), 0, .8), (koto(880.0, 1.4, 14210), .5, .10), (koto(622.3, 1.4, 14211), .95, .08))


@sound('mokuton.ouka_kekkai.yaiba', ja='花びらの刃が舞う', en='Blades of petals dance', var=3, dist=40)
def _(k):
    s = .6
    a = bp(noise(.22, 14300 + k, .1), 2400, 8800) * env(.22, (0, 0), (.02, 1), (.09, .35), (.22, 0))
    return mix(s, (a, 0, 1.0), (a, .085, .75), (hazure(.45, 14310 + k, swell(.45, .08, 1, 1.8), 1800, 7000), .02, .6), (bell((2349.3, 2489.0, 2793.8)[k], .5, 14320 + k, .3), .02, .14))


@sound('mokuton.ouka_kekkai.iki', ja='風がやみ、花が幹へ吸い寄せられる', en='The wind dies and the blossoms draw inward', dist=72)
def _(k):
    s = .75
    t = T(s)
    suu = bp(noise(s, 14400, .3), 500, 4200) * (t / s) ** 2.4 * np.interp(t, [0, .70, s], [1, 1, 0])
    return mix(s, (suu, 0, 1.1), (hazure(s, 14410, (t / s) ** 2 * np.interp(t, [0, .70, s], [1, 1, 0]), 2000, 7600), 0, .7), (sine(glide(s, 330, 660, .4)) * (t / s) ** 2 * np.interp(t, [0, .70, s], [1, 1, 0]), 0, .25), (koto(311.1, .6, 14420), 0, .22))


@sound('mokuton.ouka_kekkai.chiru', ja='桜が一斉に散る', en='Every blossom scatters at once', dist=96)
def _(k):
    s = 4.0
    f = [293.7 * 2 ** (q / 12) for q in (24, 20, 19, 13, 12, 8, 7, 1, 0)]
    ne = [(koto(q, 2.2, 14500 + i), .10 + .055 * i, .40) for i, q in enumerate(f)]
    t = T(s)
    fubuki = (bp(noise(s, 14520, .2), 900, 6800) * .7 + hazure(s, 14521, 1.0, 1700, 7400) * .7) * np.interp(t, [0, .015, .35, 1.2, 2.6, s], [0, 1, .7, .42, .16, 0]) * (.8 + .2 * wobble(s, 5, .8, 14522))
    return drive(mix(s, (thump(.5, 210, 96, .02, .09), 0, .9), (fubuki, 0, 1.0), *ne, (koto(146.8, 2.8, 14530), .02, .55), (koto(587.3, 2.4, 14531), 1.05, .30), (bell(1174.7, 2.6, 14540, .3), .02, .16)), 1.15)


# ---------------------------------------------------------------- 五重塔・心柱

def daiku(s, seed, times, base=520, amp=1.0):
    """木と木が嵌まる音の並び: times=[(時刻, 強さ, 高さの倍率)]"""
    return mix(s, *[(kon(.30, base * m, seed + i, .055), t, a * amp) for i, (t, a, m) in enumerate(times)])


@sound('mokuton.gojuunotou.tsuchi', ja='宮大工の槌音', en='A temple carpenter\'s mallet', var=2, dist=88)
def _(k):
    s = 1.1
    return drive(mix(s, (thump(.30, 260, 118, .02, .06), 0, .8), (kon(.7, (610, 655)[k], 15000 + k, .12), 0, 1.0), (kon(.5, (1220, 1290)[k], 15010 + k, .05), .002, .5), (bp(noise(.06, 15020 + k, .1), 1800, 6000) * env(.06, (0, 1), (.06, 0)), 0, .5), (kon(.4, (590, 640)[k], 15030 + k, .08), .19, .16), (kon(.4, (580, 630)[k], 15040 + k, .08), .34, .07)), 1.25)


@sound('mokuton.gojuunotou.kumu', ja='木組みが飛んできて、次々に嵌まる', en='Timbers fly in and lock together', var=2, dist=80)
def _(k):
    s = 1.0
    r = np.random.default_rng(15100 + k)
    tt = [(.02 + .034 * i + r.uniform(-.008, .008), .28 + .035 * i, r.uniform(.8, 1.9)) for i in range(11)]
    fu = bp(noise(s, 15110 + k, .2), 500, 3800) * env(s, (0, .5), (.10, .8), (.40, .5), (.52, 0), (s, 0))
    return drive(mix(s, (fu, 0, .55), (daiku(s, 15120 + k * 40, tt, 640), 0, .8), (kon(.4, 470, 15190 + k, .10), .455, 1.0), (thump(.35, 190, 84, .025, .07), .455, .85), (kon(.3, 980, 15195 + k, .05), .46, .5)), 1.25)


@sound('mokuton.gojuunotou.fuutaku', ja='四隅の風鐸が鳴る', en='The four wind bells ring', dist=88)
def _(k):
    s = 2.6
    return mix(s, *[(bell(f, 2.3, 15200 + i, .5), .0 + d, a) for i, (f, d, a) in enumerate(((1046.5, 0, .5), (1108.7, .045, .42), (1568.0, .11, .34), (1661.2, .19, .28), (1046.5, .46, .16), (1568.0, .60, .12)))], (kon(.12, 2400, 15220, .02), 0, .5))


@sound('mokuton.gojuunotou.kishimu', ja='吊られた心柱が軋みながら下りる', en='The heart pillar creaks as it is lowered', dist=88)
def _(k):
    s = 2.4
    t = T(s)
    a = shinari(s, 15300, np.interp(t, [0, .3, 1.0, 1.7, s], [38, 62, 30, 46, 14]), .55) * np.interp(t, [0, .06, .9, 1.7, s], [.3, 1, .5, .8, 0])
    b = lp(noise(s, 15310, .6), 420) * .5 * np.interp(t, [0, .2, 1.2, s], [0, 1, .5, 0])
    return drive(mix(s, (a, 0, 1.0), (b, 0, .4), (kon(.5, 230, 15320, .16), 0, .5), (kon(.5, 205, 15321, .16), 1.12, .35)), 1.35)


@sound('mokuton.gojuunotou.sourin', ja='金の相輪が載る', en='The golden finial is set on top', dist=112)
def _(k):
    s = 3.2
    return drive(mix(s, (kon(.4, 520, 15400, .10), 0, .9), (thump(.35, 240, 120, .02, .06), 0, .5), *[(bell(f, 2.9 - .15 * i, 15410 + i, .45), .012 * i, a) for i, (f, a) in enumerate(((523.3, .55), (784.0, .42), (1108.7, .32), (1396.9, .24), (2093.0, .16)))], *[(bell(1700 + 130 * i, .8, 15430 + i, .3), .10 + .045 * i, .12) for i in range(9)]), 1.1)


@sound('mokuton.gojuunotou.nuku', ja='心柱が抜ける', en='The heart pillar slips free', dist=96)
def _(k):
    s = .7
    t = T(s)
    kaze = bp(noise(s, 15500, .3), 260, 2600) * np.interp(t, [0, .06, .20, s], [0, .3, 1, 0])
    return drive(mix(s, (kon(.4, 330, 15510, .10), 0, 1.0), (thump(.3, 170, 90, .02, .07), 0, .7), (kaze, 0, .9), (daiku(s, 15520, [(.09, .3, 1.2), (.125, .35, 1.1), (.155, .4, 1.0), (.18, .45, .9)], 700), 0, .7)), 1.3)


@sound('mokuton.gojuunotou.otosu', ja='心柱が大地を打つ', en='The heart pillar strikes the earth', dist=144)
def _(k):
    s = 3.0
    t = T(s)
    hibiki = lp(noise(s, 15600, .7), 260) * env(s, (0, 1), (.35, .5), (1.4, .16), (s, 0))
    kuzu = kishi(s, 15610, np.interp(t, [0, .1, .6, s], [90, 60, 18, 1]), 420, .02) * np.interp(t, [0, .05, .8, 1.8, s], [1, .9, .4, .1, 0])
    return drive(mix(s, (thump(1.2, 150, 42, .05, .22), 0, 1.15), (kon(.9, 196, 15620, .22), 0, 1.0), (kon(.6, 392, 15621, .10), .004, .6), (bp(noise(.16, 15630, .1), 700, 5200) * env(.16, (0, 1), (.03, .6), (.16, 0)), 0, .9), (tsuchi(1.6, 15640, 900), 0, .6), (hibiki, 0, .5), (kuzu, .02, .6), *[(bell(f, 2.4, 15650 + i, .5), .02 + .03 * i, .15) for i, f in enumerate((523.3, 1046.5, 1108.7, 1568.0))]), 1.6)


@sound('mokuton.gojuunotou.hiraku', ja='塔がほどけ、木の蓮が咲く', en='The pagoda unfolds into a wooden lotus', dist=128)
def _(k):
    s = 3.6
    r = np.random.default_rng(15700)
    tt = sorted((float(q) ** 1.4 * .85, float(r.uniform(.2, .5)), float(r.uniform(.5, 1.7))) for q in r.uniform(0, 1, 26))
    f = (293.7, 440.0, 587.3, 659.3, 880.0, 987.8, 1174.7, 1318.5, 1760.0)
    kaze = bp(noise(s, 15710, .25), 420, 4600) * env(s, (0, .4), (.14, 1), (.7, .45), (1.8, .12), (s, 0))
    return drive(mix(s, (thump(.4, 200, 96, .02, .09), 0, .7), (daiku(s, 15720, tt, 560), 0, .8), (kaze, 0, .7), (hazure(1.8, 15730, swell(1.8, .3, 1, 1.4)), .05, .6), *[(koto(q, 2.4, 15740 + i), .10 + .062 * i, .42) for i, q in enumerate(f)], (bell(1174.7, 2.6, 15760, .3), .66, .16)), 1.15)


@sound('mokuton.gojuunotou.chiru', ja='木の蓮が葉になって散る', en='The wooden lotus scatters into leaves', dist=96)
def _(k):
    s = 3.2
    t = T(s)
    return mix(s, (hazure(s, 15800, np.interp(t, [0, .03, .5, 1.6, s], [.2, 1, .8, .3, 0]), 1300, 6400), 0, 1.0), (bp(noise(s, 15810, .3), 500, 3000) * env(s, (0, .2), (.2, 1), (1.0, .4), (s, 0)), 0, .35), *[(koto(q, 2.2, 15820 + i), .12 + .20 * i, .24) for i, q in enumerate((880.0, 659.3, 587.3, 440.0))])


# ---------------------------------------------------------------- 高下駄

def geta(s, base, seed, amp=1.0):
    """下駄の歯が地を打つ: 乾いた桐の、角のある一打。先に歯、わずかに遅れて台が鳴る"""
    return mix(s, (kon(s, base, seed, .045), 0, amp), (kon(s * .8, base * 1.52, seed + 1, .026), .012, .55 * amp), (bp(noise(.03, seed + 2, .1), 1600, 7000) * env(.03, (0, 1), (.03, 0)), 0, .4 * amp), (thump(.10, 230, 130, .015, .02), 0, .4 * amp))


@sound('mokuton.takageta.karan', ja='下駄がカランと鳴る', en='A geta clacks', var=2, dist=32)
def _(k):
    s = .42
    return drive(mix(s, (geta(s, (742, 768)[k], 16000 + 10 * k), 0, 1.0), (geta(.3, (1010, 1046)[k], 16100 + 10 * k), .055, .30)), 1.1)


@sound('mokuton.takageta.koron', ja='下駄がコロンと鳴る', en='A geta clops', var=2, dist=32)
def _(k):
    s = .42
    return drive(mix(s, (geta(s, (548, 562)[k], 16200 + 10 * k), 0, 1.0), (geta(.3, (660, 690)[k], 16300 + 10 * k), .070, .26)), 1.1)


@sound('mokuton.takageta.nobiru', ja='下駄の歯が入れ子に伸びる', en='Geta teeth telescope upward', dist=48)
def _(k):
    s = .95
    tt = [(.10 + .115 * i, .55 + .12 * i, .72 + .17 * i) for i in range(4)]
    return drive(mix(s, (geta(.3, 520, 16400), 0, .9), (daiku(s, 16420, tt, 700), .10, .8), (shinari(s, 16440, np.interp(T(s), [0, .1, .6, s], [30, 70, 130, 40]), .30) * env(s, (0, 0), (.10, 1), (.6, .6), (.8, 0), (s, 0)), 0, .5), (kon(.4, 1180, 16450, .07), .60, .8)), 1.15)


@sound('mokuton.takageta.chijimu', ja='下駄の歯がぱちんと縮む', en='The geta snap back to size', dist=40)
def _(k):
    s = .62
    tt = [(.02 + .062 * i, .45 + .1 * i, 1.25 - .15 * i) for i in range(4)]
    return drive(mix(s, (daiku(s, 16500, tt, 760), 0, .8), (geta(.35, 860, 16520), .275, 1.1), (bp(noise(.02, 16530, .1), 2500, 9000) * env(.02, (0, 1), (.02, 0)), .275, .8)), 1.15)


@sound('mokuton.takageta.tobu', ja='しなった歯が体を弾き上げる', en='The springy teeth fling the wearer up', dist=48)
def _(k):
    s = .8
    kaze = bp(noise(s, 16600, .25), 500, 3600) * env(s, (0, .1), (.07, 1), (.30, .3), (s, 0))
    return drive(mix(s, (geta(.35, 470, 16610), 0, 1.0), (shinari(.35, 16620, np.interp(T(.35), [0, .35], [190, 60]), .28) * env(.35, (0, 1), (.35, 0)), .01, .6), (kaze, .02, .6), (kon(.4, 940, 16630, .05), .05, .4)), 1.15)


@sound('mokuton.takageta.fumu', ja='歯の輪が起き上がり、足をすくう', en='A ring of geta teeth clatters up', dist=72)
def _(k):
    s = 1.35
    r = np.random.default_rng(16700)
    tt = [(.05 + .30 * q ** .8 + float(r.uniform(-.006, .006)), .26 + .30 * (1 - q), .85 + .75 * q) for q in np.linspace(0, 1, 15)]
    return drive(mix(s, (thump(.5, 170, 62, .03, .10), 0, 1.0), (geta(.5, 430, 16710), 0, 1.0), (geta(.4, 640, 16720), .018, .7), (daiku(s, 16740, tt, 720), 0, .8), (tsuchi(.8, 16790, np.interp(T(.8), [0, .8], [420, 20])), .02, .35)), 1.35)
