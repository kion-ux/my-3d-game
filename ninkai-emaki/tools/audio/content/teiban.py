"""忍者物の定番の型20術（忍法・口寄せ・体術・封癒・瞳術）の音"""
from band import chudo, kane, odaiko, rim, shime, suzu
from dsp import *
from nksound import sound
from parts import *


def tsuzumi(k=0, f=310, s=.9):
    """小鼓の「ぽん」: 皮がゆるんで高さがすっと下がり、胴が短く鳴る"""
    t = T(s)
    f0 = f * (1 + .34 * np.exp(-t / .035))
    x = sine(f0, s) * hit(s, .001, .11) + sine(f0 * 1.59, s) * hit(s, .001, .05) * .42 + sine(f0 * 2.31, s) * hit(s, .001, .028) * .25
    return x + bp(noise(s, 20 + k), 700, 3200) * hit(s, .001, .012) * .8 + sine(f * .52, s) * hit(s, .003, .16) * .4


def moku(s, seed, tau=.16):
    """やわらかい煙が噴き出す「もふ」"""
    return tvf(noise(s, seed, .7), 160, 420 + 3000 * np.exp(-T(s) / .06)) * hit(s, .006, tau)


# ================================================================ 変化・狸の葉
@sound('ninpo.henge.happa', ja='柿の葉をつまむ', en='A persimmon leaf is plucked', vol=.7)
def _(k):
    s = .5
    return reverb(mix(s, (paper(.24, 9101, 120, 4200) * .7, .0, 1), (wood(.1, 1250, 9102, .012), .02, .35), (whoosh(.3, 9103, 700, 2600, .4, .1, .5), .12, .4)), .4, .12)


@sound('ninpo.henge.petari', ja='葉を額にはる', en='The leaf is slapped on the brow', vol=.8)
def _(k):
    s = .36
    x = smack(s, 9111, 600, 3600, .010) * .9 + drop(s, 420, 900, .012, .03) * .5 + sine(glide(s, 420, 250, .03)) * hit(s, .001, .035) * .6
    return reverb(drive(x, 1.4), .25, .10)


@sound('ninpo.henge.pon', ja='ぽんと化ける', en='Pon! A new shape', var=3, dist=32)
def _(k):
    s = 1.2
    x = mix(s, (tsuzumi(k, 300 + 22 * k), 0, 1.0), (moku(.8, 9121 + k, .20), .004, .75), (smack(.2, 9124 + k, 500, 4200, .012), 0, .45), (paper(.5, 9127 + k, 90, 3800), .10, .16))
    return reverb(drive(x, 1.5), .7, .16)


@sound('ninpo.henge.toku', ja='化けの皮がはがれる', en='The disguise drops', var=2, dist=28)
def _(k):
    s = 1.3
    x = mix(s, (moku(.7, 9131 + k, .16), 0, .8), (tsuzumi(k, 235), .01, .75), (whoosh(.4, 9133 + k, 400, 2200, .3, .3, .4), .05, .5), (paper(.7, 9135 + k, 60, 3600), .28, .2))
    return reverb(drive(x, 1.4), .7, .16)


@sound('ninpo.henge.bareta', ja='尾を見とがめられる', en='The tail is noticed', vol=.85)
def _(k):
    s = 1.0
    x = mix(s, (rim(0), 0, .8), (rim(1), .11, .9), (sine(glide(.35, 620, 1180, .05)) * hit(.35, .004, .09), .10, .4), (pluck(740, .6, .992, .8, .1, 9141, .5), .11, .5))
    return reverb(drive(x, 1.3), .5, .14)


@sound('ninpo.henge.fuiuchi', ja='葉陰からの不意打ち', en='Ambush from under the leaf', var=2, dist=30)
def _(k):
    s = 1.0
    x = mix(s, (whoosh(.24, 9151 + k, 900, 5200, .5, .2, .7), 0, .8), (thump(.4, 190, 60, .03, .08), .03, 1.0), (smack(.3, 9153 + k, 600, 4600, .013), .03, .8), (tsuzumi(k, 420), .05, .7), (paper(.5, 9155 + k, 110, 4600), .08, .28))
    return reverb(drive(x, 1.6), .5, .15)


# ================================================================ 鼠算・千人分身
def ki(s=1.0, f=1480, tau=.10):
    """拍子木: 樫の角材がかち合う、硬く澄んだ「チョン」"""
    return (sine(f, s) * hit(s, .0006, tau) + sine(f * 1.62, s) * hit(s, .0005, tau * .55) * .6 + sine(f * 2.74, s) * hit(s, .0004, tau * .3) * .4
            + sine(f * .5, s) * hit(s, .001, .035) * .5 + bp(noise(s, 9201), 1800, 8000) * hit(s, .0003, .005) * .9)


def dama(seed, f=1150, tau=.022):
    """算盤の玉がひとつ弾かれる「カチ」"""
    s = .16
    return sine(f, s) * hit(s, .0004, tau) + sine(f * 2.31, s) * hit(s, .0004, tau * .5) * .5 + sine(f * .47, s) * hit(s, .0008, tau * 1.3) * .5 + bp(noise(s, seed), 2200, 7600) * hit(s, .0003, .004) * .7


@sound('ninpo.nezumizan.gasshou', ja='合掌', en='Palms meet', vol=.9)
def _(k):
    s = .8
    x = mix(s, (smack(.2, 9211, 500, 3600, .012), 0, 1), (kane(1), 0, .22), (whoosh(.4, 9212, 300, 1500, .3, .3, .3), .04, .3))
    return reverb(drive(x, 1.3), .9, .20)


@sound('ninpo.nezumizan.hyoushigi', ja='拍子木、倍になる', en='Clappers strike: twice as many', dist=40)
def _(k):
    s = 1.3
    x = mix(s, (ki(), 0, 1.0), (ki(.6, 1510, .05), .028, .28), (whoosh(.3, 9221, 500, 2600, .4, .25, .5), .01, .45), (paper(.3, 9222, 120, 4200), .03, .22))
    return reverb(drive(x, 1.3), 1.1, .22)


@sound('ninpo.nezumizan.tama', ja='算盤の玉が鳴る', en='Abacus beads click', var=3, dist=24)
def _(k):
    s = .4
    x = mix(s, (dama(9231 + k, 1080 + 90 * k), 0, 1), (dama(9234 + k, 1240 + 60 * k, .014), .034, .55))
    return reverb(x, .3, .10)


@sound('ninpo.nezumizan.irekae', ja='するりと入れ替わる', en='Selves trade places', vol=.9)
def _(k):
    s = .7
    x = mix(s, (whoosh(.26, 9241, 500, 3000, .5, .2, .7), 0, .9), (whoosh(.26, 9242, 2600, 600, .5, .3, .7), .07, .6), (ki(.3, 1720, .03), .02, .5))
    return reverb(drive(x, 1.3), .5, .15)


@sound('ninpo.nezumizan.kakare', ja='総勢、駆けだす', en='The whole crowd charges', dist=48)
def _(k):
    s = 2.6
    rng = np.random.default_rng(9251)
    parts = [(odaiko(0), 0, 1.0), (whoosh(.5, 9252, 200, 1900, .4, .25, .6), 0, .7), (moku(1.9, 9253, .9), .05, .30)]
    # 三十一人ぶんの足音が、寄せて、ばらけて、消える
    for i in range(54):
        at = .04 + 1.9 * (i / 54) ** .9 + rng.uniform(-.015, .015)
        parts.append((thump(.12, 150 + rng.uniform(-30, 60), 70, .012, .022), at, .42 * np.sin(np.pi * min(1, .12 + i / 56)) + .08))
    return reverb(drive(mix(s, *parts), 1.7), .8, .16)


@sound('ninpo.nezumizan.koro', ja='玉がころがる', en='A bead bounces', var=2, vol=.7, dist=16)
def _(k):
    s = .4
    return reverb(mix(s, (dama(9261 + k, 820 + 120 * k, .03), 0, 1), (dama(9263 + k, 900 + 120 * k, .02), .11, .35), (dama(9265 + k, 960 + 120 * k, .015), .18, .15)), .3, .10)


@sound('ninpo.nezumizan.gohasan', ja='ご破算', en='The tally is wiped clean', dist=64)
def _(k):
    s = 3.0
    rng = np.random.default_rng(9271)
    parts = [(odaiko(1), 0, 1.0), (thump(.7, 130, 38, .03, .22), 0, 1.0), (wood(.5, 210, 9272, .07), .0, .9), (wood(.4, 340, 9273, .05), .03, .6), (smack(.3, 9274, 400, 3800, .02), 0, .7), (ki(1.0, 1380, .12), .0, .5)]
    # 玉が一度に床へこぼれ、跳ね、転がって静まる
    for i in range(70):
        at = .06 + 1.5 * rng.random() ** 1.9
        parts.append((dama(9280 + i, rng.uniform(760, 1500), rng.uniform(.012, .03)), at, .42 * (1 - at / 1.8) + .04))
    return reverb(drive(mix(s, *parts), 1.7), 1.2, .18)


# ================================================================ 畳返し
def bata(seed, f=150, s=.7):
    """畳が打ち合う「ばたん」: 平たい面が空気を叩き、藁の芯が鈍く受ける"""
    return (thump(s, f * 1.6, f * .8, .02, .045) * .5 + smack(s, seed, 300, 2800, .026) * 1.5 + bp(noise(s, seed + 1), 700, 3400) * hit(s, .001, .035) * 1.0 + sine(f * 2.3, s) * hit(s, .001, .05) * .5 + sine(f * 3.7, s) * hit(s, .001, .03) * .3)


@sound('ninpo.tatamigaeshi.tataku', ja='床をたたく', en='A palm slaps the floor')
def _(k):
    s = .8
    x = mix(s, (smack(.3, 9311, 420, 4200, .014), 0, 1), (thump(.4, 210, 90, .015, .06), 0, .9), (wood(.3, 260, 9312, .04), .004, .5), (paper(.4, 9313, 140, 4400), .06, .35))
    return reverb(drive(x, 1.5), .5, .14)


@sound('ninpo.tatamigaeshi.tatsu', ja='畳がばたんと立つ', en='A tatami mat slams upright', var=3, dist=28)
def _(k):
    s = .9
    x = mix(s, (whoosh(.16, 9321 + k, 300, 1800, .8, .1, .5), 0, .5), (bata(9324 + k, 150 + 12 * k), .05, 1.0), (bata(9327 + k, 170 + 12 * k, .4), .082, .45), (paper(.4, 9330 + k, 120, 4000), .08, .2))
    return reverb(drive(x, 1.5), .5, .15)


@sound('ninpo.tatamigaeshi.taoreru', ja='畳が倒れる', en='A tatami mat crashes down', var=2, dist=34)
def _(k):
    s = 1.3
    x = mix(s, (bata(9341 + k, 112), .0, 1.1), (thump(.7, 120, 40, .03, .14), .0, .8), (moku(.9, 9343 + k, .22), .02, .55), (paper(.7, 9345 + k, 100, 3800), .06, .25))
    return reverb(drive(x, 1.6), .7, .16)


@sound('ninpo.tatamigaeshi.sasaru', ja='畳に刺さる', en='It sticks in the mat', var=3, vol=.9)
def _(k):
    s = .5
    x = mix(s, (smack(.2, 9351 + k, 700, 3800, .010), 0, .9), (thump(.2, 240, 130, .01, .03), 0, .8), (pluck(210 + 20 * k, .4, .985, .5, .1, 9354 + k, .4), .008, .4))
    return reverb(drive(x, 1.4), .3, .10)


# ================================================================ 飯綱落とし
def kon(s, f=880, v=.10):
    """管狐のひと声「こん」: 高い笛がしゃくって切れる"""
    return tvf(sine(glide(s, f, f * 1.5, .03) * (1 + .012 * np.sin(2 * np.pi * 31 * T(s))), s) + .35 * sine(glide(s, f * 2, f * 3, .03), s) + .10 * noise(s, 9405), 500, np.full(len(T(s)), 5200.)) * hit(s, .008, v)


@sound('taijutsu.izunaotoshi.keri', ja='真上へ蹴り上げる', en='A kick straight up')
def _(k):
    s = .9
    x = mix(s, (whoosh(.22, 9411, 500, 3800, .6, .15, .6), 0, .8), (smack(.3, 9412, 420, 4200, .016), .14, 1.0), (thump(.4, 200, 80, .02, .06), .14, .9), (whoosh(.5, 9413, 300, 2400, .3, .4, .4), .18, .5))
    return reverb(drive(x, 1.5), .5, .14)


@sound('taijutsu.izunaotoshi.maku', ja='管狐が巻きつく', en='Wind foxes coil around', dist=32)
def _(k):
    s = 1.5
    t = T(s)
    x = tvf(noise(s, 9421), 300, 900 + 3600 * (t / s) ** 1.6) * np.minimum(1, t / .08) * (0.3 + .7 * (t / s)) * (1 + .5 * np.sin(2 * np.pi * (7 + 9 * t) * t)) * np.minimum(1, (s - t) / .2)
    return reverb(drive(mix(s, (x, 0, .8), (kon(.4, 820), .05, .30), (kon(.4, 980), .20, .24), (sine(glide(1.3, 1500, 420, .8)) * hit(1.3, .3, .5), .15, .16)), 1.4), .7, .18)


@sound('taijutsu.izunaotoshi.otosu', ja='頭から地に落ちる', en='Driven head-first into the ground', dist=56)
def _(k):
    s = 2.0
    x = mix(s, (odaiko(1), 0, .7), (thump(.6, 150, 42, .03, .16), 0, 1.1), (smack(.3, 9431, 360, 3600, .022), 0, 1.0), (moku(1.2, 9432, .34), .02, .7), (whoosh(.6, 9433, 2600, 260, .5, .05, .8), .03, .5))
    rng = np.random.default_rng(9434)
    for i in range(16):
        x = mix(s, (x, 0, 1), (wood(.08, rng.uniform(300, 900), 9440 + i, .012), .12 + .9 * rng.random() ** 1.5, .10))
    return reverb(drive(x, 1.7), .9, .17)


@sound('taijutsu.izunaotoshi.nigeru', ja='管狐が逃げる', en='A wind fox slips away', var=2, vol=.8, dist=20)
def _(k):
    s = .9
    return reverb(mix(s, (kon(.3, 900 + 80 * k, .07), 0, 1), (kon(.3, 1060 + 80 * k, .05), .16, .7), (whoosh(.6, 9451 + k, 700, 3200, .3, .3, .5), .08, .35)), .5, .15)


# ================================================================ 起爆札・千枚綴り
def pera(s, seed, f=1500, top=4800, tau=.012):
    """紙一枚の「ぺら」: 乾いた短い擦れ"""
    return tvf(noise(s, seed), f, np.full(len(T(s)), float(top))) * hit(s, .001, tau) * 2.2


def patapata(s, seed, r0, r1, f=1500, v=.5):
    """紙の札が次々めくれる: 毎秒 r0 → r1 枚"""
    rng = np.random.default_rng(seed)
    x, t, i = np.zeros(len(T(s))), .0, 0
    while t < s - .06:
        x = mix(s, (x, 0, 1), (pera(.05, seed + i, rng.uniform(.8, 1.25) * f, rng.uniform(3200, 5200), .012), t, v * rng.uniform(.5, 1)))
        t += 1 / np.interp(t / s, (0, 1), (r0, r1)) * rng.uniform(.85, 1.15)
        i += 1
    return x


@sound('fuuin.senmaitsudzuri.nageru', ja='札を投げる', en='A tag is flung')
def _(k):
    s = .8
    return reverb(drive(mix(s, (whoosh(.32, 9501, 700, 4200, .5, .1, .4), .14, .8), (pera(.12, 9502, 1700, 5200, .03), .16, .8), (smack(.12, 9503, 900, 4200, .008), .17, .4)), 1.4), .4, .12)


@sound('fuuin.senmaitsudzuri.hashiru', ja='札の帯が走る', en='A ribbon of tags takes flight', dist=32)
def _(k):
    s = 1.0
    return reverb(drive(mix(s, (patapata(.95, 9511, 16, 46), 0, .9), (whoosh(.9, 9561, 500, 3000, .3, .25, .4), 0, .45)), 1.4), .6, .16)


@sound('fuuin.senmaitsudzuri.maku', ja='札が巻き上がる', en='Tags coil into a pillar', dist=32)
def _(k):
    s = 1.7
    t = T(s)
    w = tvf(noise(s, 9571), 260, 700 + 2600 * (t / s)) * (.35 + .65 * (t / s)) * (1 + .5 * np.sin(2 * np.pi * (2.6 + 2.2 * t) * t)) * np.minimum(1, t / .1) * np.minimum(1, (s - t) / .06)
    return reverb(drive(mix(s, (patapata(1.36, 9581, 34, 58, 1300), 0, .8), (w, 0, .42), (smack(.16, 9661, 520, 3800, .014), 1.42, .9), (thump(.2, 170, 110, .02, .03), 1.42, .4)), 1.4), .7, .16)


@sound('fuuin.senmaitsudzuri.tatu', ja='札が次々に立つ', en='The tags snap upright', dist=32)
def _(k):
    s = 1.0
    x = np.zeros(len(T(s)))
    for i in range(22):
        x = mix(s, (x, 0, 1), (wood(.05, 700 + 34 * i, 9671 + i, .008), i * .0145, .38), (pera(.05, 9701 + i, 1500 + 60 * i, 5200, .010), i * .0145, .55))
    return reverb(drive(mix(s, (x, 0, 1), (rim(1), .33, .5)), 1.4), .9, .18)


@sound('fuuin.senmaitsudzuri.narasu', ja='打ち鳴らす', en='A single sharp clap', dist=40)
def _(k):
    s = 1.6
    return reverb(mix(s, (ki(.5, 1180), 0, 1.0), (smack(.1, 9731, 900, 5200, .008), 0, .8), (kane(1), .01, .12)), 1.5, .22)


@sound('fuuin.senmaitsudzuri.hazeru', ja='札が下から爆ぜていく', en='Tags burst one after another', dist=64)
def _(k):
    s = 2.6
    rng = np.random.default_rng(9741)
    x = np.zeros(len(T(s)))
    for i in range(18):
        t = i * .05 + rng.uniform(-.006, .006)
        x = mix(s, (x, 0, 1), (smack(.14, 9742 + i, 300 + 24 * i, 2600 + 120 * i, .020), t, .52 + .012 * i), (thump(.14, 190 + 9 * i, 110 + 6 * i, .012, .03), t, .34 if i % 3 == 0 else .14))
    x = mix(s, (x, 0, 1), (odaiko(1), .9, .34), (thump(.5, 210, 84, .03, .10), .9, .55), (smack(.4, 9771, 380, 4400, .06), .9, 1.5), (moku(1.5, 9772, .4), .92, .6), (tvf(noise(1.5, 9773), 900, 5200 * np.exp(-T(1.5) * 1.6) + 900) * hit(1.5, .02, .5), .95, .32))
    return reverb(drive(x, 1.7), 1.1, .18)


@sound('fuuin.senmaitsudzuri.pon', ja='最後の一枚', en='One last tag pops', dist=32)
def _(k):
    s = .9
    return reverb(drive(mix(s, (tsuzumi(1), 0, .8), (smack(.1, 9781, 600, 4200, .012), 0, .6), (pera(.3, 9782, 1200, 4200, .12), .05, .3)), 1.4), .7, .18)


# ================================================================ 眠り猫
def nyaku(s, f0, f1, f2, op, seed, breath=.18):
    """猫の声: 倍音の多い声帯を、口の開き op(0..1 の列) で動く三つの共鳴に通す"""
    t = T(s)
    n = len(t)
    f = np.interp(t / s, (0, .28, .7, 1), (f0, f1, f1 * .92, f2)) * (1 + .010 * np.sin(2 * np.pi * 6.2 * t))
    ph = 2 * np.pi * np.cumsum(f) / SR
    src = sum(np.sin(k * ph) / k ** 1.15 for k in range(1, 15)) + breath * noise(s, seed)
    o = np.interp(t / s, np.linspace(0, 1, len(op)), op)
    y = np.zeros(n)
    for a, b, q, g in ((420, 1050, .16, 1.0), (1500, 2100, .10, .7), (2900, 3500, .08, .35)):
        c = a + (b - a) * o
        y += g * tvf(src, c * (1 - q), c * (1 + q))
    return y


@sound('doujutsu.nemurineko.deru', ja='木彫りの猫が現れる', en='A carved cat pops up', vol=.9)
def _(k):
    s = 1.0
    x = mix(s, (wood(.16, 620, 9801, .03), 0, 1), (wood(.12, 940, 9802, .02), .09, .7), (wood(.1, 780, 9803, .02), .17, .6), (moku(.6, 9804, .12), 0, .4), (pera(.2, 9805, 1400, 4600, .05), .05, .4))
    return reverb(drive(x, 1.3), .5, .15)


@sound('doujutsu.nemurineko.akubi', ja='猫が大あくびをする', en='The cat yawns', dist=20)
def _(k):
    s = 1.5
    e = np.interp(T(s) / s, (0, .06, .35, .72, 1), (0, .7, 1, .45, 0))
    x = nyaku(s, 430, 610, 330, (.1, .55, 1, 1, .7, .15), 9811) * e
    x = mix(s + .3, (x, 0, .42), (tvf(noise(.7, 9812), 600, np.linspace(3000, 900, len(T(.7)))) * swell(.7, .3, 1.2, 1.6), .85, .20), (smack(.06, 9813, 700, 2600, .010), 1.44, .25))
    return reverb(x, .6, .16)


@sound('doujutsu.nemurineko.uturu', ja='あくびがうつる', en='The yawn is caught', var=3, vol=.85, dist=20)
def _(k):
    s = 1.0
    f = (392, 440, 523)[k]
    x = mix(s, (sine(glide(s, f * 1.5, f, .22)) * swell(s, .15, 1, 2.0), 0, .34), (sine(glide(s, f * 3, f * 2, .22)) * swell(s, .12, 1, 2.6), 0, .12), (tvf(noise(s, 9821 + k), 500, np.linspace(2600, 700, len(T(s)))) * swell(s, .3, 1.2, 1.6), 0, .30))
    return reverb(x, .9, .25)


@sound('doujutsu.nemurineko.wareru', ja='鼻ちょうちんが割れる', en='A snot bubble pops', var=2, vol=.8, dist=16)
def _(k):
    s = .3
    return reverb(mix(s, (sine(glide(.08, 700 + 120 * k, 1900, .03)) * hit(.08, .001, .014), 0, .8), (smack(.08, 9831 + k, 1200, 5200, .005), 0, .5)), .25, .12)


@sound('doujutsu.nemurineko.suzume', ja='雀が鳴く', en='A sparrow chirps', var=2, vol=.8, dist=20)
def _(k):
    s = .9
    rng = np.random.default_rng(9841 + k)
    x = np.zeros(len(T(s)))
    for i, t in enumerate((0, .16, .24, .46, .58)[k:]):
        d, f = .075, rng.uniform(3300, 4100)
        w = sine(np.concatenate([np.linspace(f * .82, f * 1.18, len(T(d)) // 2), np.linspace(f * 1.18, f * .72, len(T(d)) - len(T(d)) // 2)])) * np.sin(np.pi * T(d) / d) ** .7
        x = mix(s, (x, 0, 1), (w, t, .5))
    return reverb(x, .7, .18)


@sound('doujutsu.nemurineko.kieru', ja='木彫りの猫が木屑に返る', en='The carved cat falls to shavings', vol=.8, dist=20)
def _(k):
    s = .9
    x = mix(s, (wood(.1, 700, 9851, .02), 0, .7), (moku(.6, 9852, .12), .02, .5))
    for i in range(9):
        x = mix(s, (x, 0, 1), (wood(.06, 900 + 110 * (i * 7 % 5), 9853 + i, .008), .06 + i * .045, .26), (pera(.08, 9863 + i, 1800, 5200, .012), .05 + i * .05, .3))
    return reverb(x, .5, .15)


# ================================================================ 精霊馬・先祖の陣
def hizume(seed, f=150):
    """蹄ひとつ: 割り箸の脚なので、土の「どっ」に木の「こっ」が混じる"""
    return mix(.22, (thump(.2, f, 62, .014, .040), 0, 1), (wood(.08, 720 + (seed * 37) % 260, seed, .010), 0, .34), (smack(.05, seed + 1, 300, 1700, .008), 0, .28))


def yobigoe(s, f, seed):
    """遠い鬨の声。ひとりの声ではなく、風にまぎれた大勢"""
    x = 0
    for i, r in enumerate((.98, 1.0, 1.013, 1.49, 1.51)):
        g = np.interp(T(s) / s, (0, .12, .6, 1), (f * r * .84, f * r * 1.04, f * r, f * r * .80))
        x = x + saw(g, None, seed + i) * (.5 if i > 2 else 1)
    return (bp(x, 420, 900) + bp(x, 1000, 1500) * .5 + lp(noise(s, seed + 9), 1600) * .25) * swell(s, .22, 1.2, 1.5)


@sound('kuchiyose.shouryouuma.oku', ja='胡瓜の馬と茄子の牛を置く', en='A cucumber horse and an eggplant ox are set down', vol=.8, dist=16)
def _(k):
    s = .5
    x = mix(s, (wood(.08, 1180, 9901, .010), 0, .8), (wood(.08, 1020, 9902, .010), .045, .6), (drop(.12, 300, 190, 0, .03), .01, .5), (wood(.08, 860, 9903, .012), .16, .8), (wood(.08, 940, 9904, .010), .20, .5), (drop(.14, 220, 140, 0, .035), .17, .5))
    return reverb(drive(x, 1.3), .3, .12)


@sound('kuchiyose.shouryouuma.hi', ja='迎え火がともる', en='A welcoming fire is lit', vol=.85, dist=20)
def _(k):
    s = 1.8
    x = mix(s, (tvf(noise(.5, 9911), 500, 900 + 3400 * np.exp(-T(.5) / .10)) * hit(.5, .02, .12), 0, .8), (lp(noise(1.6, 9912, .8), 700) * swell(1.6, .25, 1, 1.4), .05, .4), (kane(0), .10, .22))
    x = mix(s, (x, 0, 1), (grains(1.5, 16, 9913, 1400, 5200, (.001, .006), (.2, 1), 3), .08, .4))
    return reverb(x, .8, .2)


@sound('kuchiyose.shouryouuma.sodatu', ja='胡瓜がみるみる育つ', en='The cucumbers swell into horses', dist=36)
def _(k):
    s = 1.3
    x = mix(s, (moku(1.0, 9921, .28), 0, .7))
    # つるの軋みが、七頭ぶん次々に
    for i, t in enumerate((0, .07, .07, .14, .14, .21, .21)):
        f = 170 + 24 * (i * 3 % 7)
        x = mix(s, (x, 0, 1), (tvf(saw(glide(.34, f, f * 2.3, .16), None, 9922 + i), 200, 2400) * wobble(.34, 38, .8, 9930 + i) * swell(.34, .7, 1.2, 1.4), t, .22), (pera(.1, 9940 + i, 1200, 4600, .016), t + .30, .5), (tsuzumi(i, 250 + 20 * (i % 4), .5), t + .30, .28))
    return reverb(drive(x, 1.5), .8, .16)


@sound('kuchiyose.shouryouuma.inanaki', ja='七頭がいななく', en='Seven horses neigh', dist=64)
def _(k):
    s = 1.7
    x = mix(s, (odaiko(0), 0, .5))
    for i, (t, f, v) in enumerate(((0, 760, 1), (.09, 640, .6), (.17, 860, .5), (.26, 700, .45))):
        d = 1.0
        u = T(d) / d
        g = np.interp(u, (0, .10, .35, 1), (f * .7, f * 1.45, f * 1.2, f * .52)) * (1 + .10 * np.sin(2 * np.pi * (15 - 5 * u) * T(d)))
        y = saw(g, None, 9951 + i)
        y = (bp(y, 700, 1500) + bp(y, 1900, 3000) * .7 + bp(noise(d, 9961 + i), 1200, 3600) * .35) * (.55 + .45 * np.sin(2 * np.pi * (15 - 5 * u) * T(d) + 1)) * np.interp(u, (0, .05, .5, 1), (0, 1, .7, 0))
        x = mix(s, (x, 0, 1), (y, t, .42 * v))
    x = mix(s, (x, 0, 1), (suzu(0), .02, .3), (yobigoe(1.2, 176, 9971), .35, .16))
    return reverb(drive(x, 1.4), 1.2, .24)


@sound('kuchiyose.shouryouuma.kakeru', ja='先祖の騎馬が駆け抜ける', en='Ancestral cavalry thunders past', dist=64)
def _(k):
    s = 2.4
    rng = np.random.default_rng(9981)
    parts = [(odaiko(0), 0, .9), (chudo(0), .28, .4), (chudo(1), .56, .4), (chudo(0), .84, .4), (yobigoe(1.7, 150, 9982), 0, .30), (tvf(noise(1.9, 9983, .5), 120, 1500) * swell(1.9, .45, 1.2, 1.5), 0, .40)]
    # 七頭の三拍子（ぱからっ）。少しずつずれて重なる
    for h in range(7):
        o, v = rng.uniform(0, .10), .55 if h else .9
        for b in range(8):
            for j, d in enumerate((0, .062, .115)):
                t = o + b * .235 + d
                parts.append((hizume(int(9990 + h * 30 + b * 3 + j), 150 + 14 * (h % 4)), t, v * (.50, .40, .62)[j] * np.interp(t, (0, .5, 1.5, 2.1), (.7, 1, .8, .05))))
    return reverb(drive(mix(s, *parts), 1.7), .9, .15)


@sound('kuchiyose.shouryouuma.tuku', ja='槍が貫く', en='A spear runs through', var=2, dist=40)
def _(k):
    s = .8
    x = mix(s, (thump(.4, 230, 74, .025, .060), 0, .7), (smack(.14, 10203 + k, 700, 4800, .012), 0, 1.0), (whoosh(.22, 10201 + k, 900, 5200, .25, .1, .8), 0, .9), (metal(.5, 1240 + 160 * k, 10205 + k, .16, .5, 6), .004, .30))
    return reverb(drive(x, 1.7), .6, .16)


@sound('kuchiyose.shouryouuma.kaeru', ja='茄子の牛がゆっくり帰る', en='The eggplant ox plods home', vol=.9, dist=36)
def _(k):
    s = 4.6
    x = mix(s, (moku(1.0, 10211, .24), 0, .5))
    # のんびりした牛の声、からんころんと鈴、ひぐらしの代わりに鉦ひとつ
    d = 1.3
    u = T(d) / d
    g = np.interp(u, (0, .2, .7, 1), (118, 156, 148, 104))
    y = saw(g, None, 10212)
    y = tvf(y, 90, np.interp(u, (0, .25, .7, 1), (300, 1100, 900, 300))) * np.interp(u, (0, .15, .7, 1), (0, 1, .8, 0))
    x = mix(s, (x, 0, 1), (y, .30, .42), (kane(0), .15, .25), (kane(0), 3.2, .16))
    for i in range(6):
        x = mix(s, (x, 0, 1), (hizume(10220 + i * 3, 120), 1.0 + i * .56, .30), (bell((640, 720)[i % 2], .9, 10230 + i, .14), 1.05 + i * .56, .20))
    return reverb(x, 1.6, .28)


# ================================================================ 体術・だいだら法師
def yamanari(s, seed, lo=34, hi=420):
    """腹に響く地鳴り: 低い唸りの粒立ちが、ゆっくり波打つ"""
    x = tvf(noise(s, seed, 1.0), lo, hi, slope=18) * (.55 + .45 * wobble(s, 7, .9, seed + 1))
    return x + sine(47 + 5 * np.sin(T(s) * 5.1), s) * .35 * (.6 + .4 * wobble(s, 5, .9, seed + 2))


def kishimi(s, seed, f0=70, f1=130):
    """荒縄と筋がぎりぎりと張る音"""
    t = T(s)
    f = np.interp(t, (0, s), (f0, f1)) * (1 + .10 * wobble(s, 9, 1, seed))
    p = np.cumsum(f) / SR
    g = (np.sin(2 * np.pi * p) > .72).astype(float) * (.5 + .5 * wobble(s, 14, 1, seed + 3))
    return bp(np.diff(g, prepend=0) * 3 + g * noise(s, seed + 5) * .5, 260, 2300) * env(s, (0, 0), (s * .2, .7), (s * .8, 1), (s, 0))


def tatara(seed, f=62, v=1.0, s=2.2):
    """巨人の足: 大太鼓より重い一打と、遅れて返る地の皮の震え"""
    x = thump(s, 190, f * .62, .07, .42) * 1.8 + modes(s, np.array([f * 1.5, f * 2.4, f * 3.7, f * 5.6]), [.36, .26, .16, .09], [1, .8, .5, .3], seed, bend=.35, bend_tau=.05)
    return (x + bp(noise(s, seed + 1, .5), 160, 2600) * hit(s, .001, .07) * 1.1 + grains(s, np.interp(T(s), (0, .15, .8, s), (30, 220, 60, 0)), seed + 2, 240, 2600, (.003, .018)) * .55) * v


@sound('taijutsu.daidara.jinari', ja='足もとから地鳴りがする', en='The ground groans underfoot', dist=64)
def _(k):
    s = 3.4
    x = yamanari(s, 11001) * env(s, (0, 0), (.25, .5), (1.6, .9), (2.6, 1), (s, 0)) * 1.3
    x = mix(s, (x, 0, 1), (tatara(11010, 70, .8, 1.2), .22, 1.0), *[(grains(.3, 90, 11020 + i, 500, 3200, (.003, .02)) * hit(.3, .003, .09), .5 + .31 * i, .35) for i in range(8)])
    return reverb(drive(x, 1.6), 1.0, .16, hi=2600)


@sound('taijutsu.daidara.fukureru', ja='体がむくりと膨れ上がる', en='A body swells to giant size', dist=90)
def _(k):
    s = 2.6
    t = T(s)
    iki = tvf(noise(s, 11101, .6), np.interp(t, (0, .25, 1.0, s), (120, 380, 200, 100)), np.interp(t, (0, .22, 1.0, s), (500, 2600, 900, 300))) * env(s, (0, 0), (.16, 1), (.5, .5), (1.4, .15), (s, 0))
    kara = saw(np.interp(t, (0, .3, s), (64, 41, 38)) * (1 + .02 * np.sin(t * 31)), None, 11103)
    kara = tvf(kara, 40, np.interp(t, (0, .2, 1, s), (200, 900, 420, 160))) * env(s, (0, 0), (.10, 1), (.8, .6), (s, 0))
    x = mix(s, (thump(1.4, 160, 36, .10, .34), .03, 1.5), (iki, 0, .9), (kara, 0, .8), (kishimi(1.1, 11110), 0, .8), (cloth_(.8, 11120), .08, .6), (chudo(1), .05, .5))
    return reverb(drive(x, 1.6), 1.2, .18, hi=3000)


def cloth_(s, seed):
    """藁の大蓑がざわりと鳴る"""
    return grains(s, 420, seed, 1200, 6500, (.002, .010)) * swell(s, .3) + bp(noise(s, seed + 1), 900, 5200) * swell(s, .25) * .4


@sound('taijutsu.daidara.ageru', ja='巨人が身じろぎする', en='The giant shifts its weight', var=2, vol=.9, dist=64)
def _(k):
    s = 1.5
    x = mix(s, (whoosh(1.1, 11201 + k, 90, 620, .5, .5, .5), 0, 1.6), (lp(cloth_(1.1, 11210 + k), 3000), .05, .35), (kishimi(.8, 11220 + k, 50, 84), .1, .35), (grains(1.0, 40, 11230 + k, 260, 1600, (.004, .02)) * swell(1.0, .3), .2, .6))
    return reverb(drive(x, 1.4), .9, .16, hi=3600)


@sound('taijutsu.daidara.ashi', ja='山のような足が下りる', en='A foot like a hill comes down', var=2, dist=120)
def _(k):
    s = 2.8
    x = mix(s, (tatara(11301 + 10 * k, 58 + 4 * k, 1.1, 2.4), 0, 1), (chudo(0), .004, .5), (crackle(.9, 11330 + k), .02, .6), (yamanari(1.8, 11340 + k) * hit(1.8, .05, .6), .1, .7))
    return reverb(lp(drive(x, 1.8), 2400), 1.2, .17, hi=2000)


def crackle(s, seed):
    """土と根がめりめりと割れる"""
    g = rng(seed)
    return mix(s, *[(wood(.18, g.uniform(180, 520), seed + i, g.uniform(.012, .035)), float(g.uniform(0, s * .6)), g.uniform(.3, .9)) for i in range(9)])


@sound('taijutsu.daidara.waku', ja='足跡に水が湧く', en='Water wells up in the footprint', var=2, dist=36)
def _(k):
    s = 2.0
    g = rng(11401 + k)
    x = mix(s, *[(drop(.22, g.uniform(260, 420), g.uniform(560, 1100), .02, .045), float(g.uniform(.05, 1.5) ** 1.15), g.uniform(.25, .8)) for _ in range(17)])
    x = x + tvf(noise(s, 11410 + k, .4), 260, np.interp(T(s), (0, .5, s), (500, 1700, 600))) * swell(s, .3) * .35
    return reverb(drive(x, 1.2), .8, .20)


@sound('taijutsu.daidara.tataku', ja='掌が大地を打つ', en='A palm slaps the earth', dist=120)
def _(k):
    s = 2.6
    x = mix(s, (tatara(11501, 66, 1.1, 2.2), 0, 1), (smack(.5, 11505, 200, 3200, .030), 0, 1.3), (smack(.4, 11506, 400, 2600, .020), .022, .8), (crackle(.8, 11510), .03, .6), (whoosh(.7, 11512, 120, 900, .2, .1, .5), .03, .5))
    return reverb(lp(drive(x, 1.9), 3400), 1.2, .17, hi=2600)


@sound('taijutsu.daidara.hikinuku', ja='根こそぎ引き抜く', en='Torn up by the roots', dist=90)
def _(k):
    s = 2.2
    x = mix(s, (kishimi(.6, 11601, 60, 150), 0, 1.0), (crackle(.7, 11610), .05, 1.0), (crackle(.8, 11620), .28, 1.1), (tatara(11630, 80, .8, 1.4), .30, .9), (grains(1.5, np.interp(T(1.5), (0, .2, 1.5), (60, 420, 0)), 11640, 300, 3000, (.003, .016)), .28, .8), (whoosh(.8, 11650, 120, 900, .4, .3, .4), .30, .7))
    return reverb(lp(drive(x, 1.5), 4200), .9, .15, hi=3000)


@sound('taijutsu.daidara.nageru', ja='空を裂いて投げる', en='Hurled across the sky', dist=90)
def _(k):
    s = 1.8
    t = T(s)
    fu = 1 + .8 * np.sin(2 * np.pi * np.cumsum(np.interp(t, (0, s), (9, 5))) / len(t) * s)
    x = tvf(noise(s, 11701, .5), 90, np.interp(t, (0, .10, .6, s), (300, 2000, 900, 260))) * env(s, (0, 0), (.08, 1), (.5, .7), (s, 0)) * (.55 + .45 * fu / 1.8)
    x = mix(s, (x, 0, 1.4), (whoosh(.5, 11710, 200, 2600, .3, .1, .6), 0, .9), (thump(.5, 140, 50, .05, .12), 0, .8), (cloth_(.6, 11720), .02, .4))
    return reverb(drive(x, 1.5), 1.2, .18, hi=3600)


@sound('taijutsu.daidara.ochiru', ja='落ちた木と岩が砕ける', en='Tree and boulder crash down', var=2, dist=140)
def _(k):
    s = 3.0
    x = mix(s, (tatara(11801 + 7 * k, 54, 1.2, 2.4), 0, 1), (crackle(1.0, 11810 + 11 * k), 0, 1.1), (crackle(1.2, 11830 + 11 * k), .18, .8), (grains(2.0, np.interp(T(2.0), (0, .1, .8, 2), (60, 420, 140, 0)), 11850 + k, 260, 3200, (.003, .018)), .02, .9), (cloth_(1.0, 11860 + k), .05, .5), (tatara(11870 + k, 76, .5, 1.0), .34, .6))
    return reverb(lp(drive(x, 1.6), 3800), 1.2, .17, hi=2600)


@sound('taijutsu.daidara.dosun', ja='山が尻もちをつく', en='A mountain sits down', dist=160)
def _(k):
    s = 4.6
    nami = yamanari(3.6, 11901, 34, 520) * env(3.6, (0, 0), (.2, 1), (1.4, .7), (3.6, 0))
    x = mix(s, (tatara(11910, 44, 1.5, 3.0), 0, 1.2), (odaiko(0), .002, .9), (chudo(0), .006, .5), (nami, .06, 1.1), (crackle(1.4, 11920), .03, .9), (tatara(11930, 60, .6, 1.4), .30, .7), (tatara(11940, 66, .4, 1.2), .52, .6), (cloth_(1.6, 11950), .1, .4),
            (grains(2.6, np.interp(T(2.6), (0, .3, 1.2, 2.6), (30, 320, 120, 0)), 11960, 240, 2800, (.003, .02)), .1, .7))
    return reverb(lp(drive(x, 1.9), 2600), 1.5, .20, hi=2000)


@sound('taijutsu.daidara.chijimu', ja='湯気を立てて縮む', en='Shrinking in a cloud of steam', dist=60)
def _(k):
    s = 3.0
    t = T(s)
    yu = tvf(noise(s, 12001, .2), np.interp(t, (0, 1.6, s), (300, 1100, 1800)), np.interp(t, (0, .2, 1.8, s), (1600, 5600, 7000, 4200))) * env(s, (0, 0), (.14, 1), (1.2, .7), (2.0, .25), (s, 0))
    iki = tvf(saw(np.interp(t, (0, 1.6, s), (46, 120, 150)), None, 12003), 60, np.interp(t, (0, .3, 1.6, s), (260, 700, 900, 300))) * env(s, (0, 0), (.2, .8), (1.4, .4), (1.8, 0), (s, 0))
    x = mix(s, (yu, 0, .8), (iki, 0, .5), (kishimi(1.4, 12010, 90, 40), .1, .3), (cloth_(1.4, 12020), .1, .35), (tsuzumi(0, 260), 1.62, .5))
    return reverb(drive(x, 1.3), .9, .16)


@sound('taijutsu.daidara.yama', ja='雲の高さの風と、山の寝息', en='High wind and the breath of a mountain', loop=True, vol=.7, dist=48)
def _(k):
    s = 7.0
    t = T(s)
    kaze = tvf(noise(s, 12101, .4), np.interp(np.sin(2 * np.pi * t / s), (-1, 1), (200, 420)), np.interp(np.sin(4 * np.pi * t / s + 1), (-1, 1), (700, 1700)), slope=14) * (.6 + .4 * wobble(s, 1.2, .8, 12102)) * .5
    iki = tvf(noise(s, 12103, 1.0), 40, np.interp(np.sin(2 * np.pi * t / 3.5), (-1, 1), (120, 520))) * (.5 + .5 * np.sin(2 * np.pi * t / 3.5)) * .9
    x = mix(s, (kaze, 0, 1), (iki, 0, 1), *[(sine(np.interp(T(.22), (0, .08, .22), (2100, 2700, 1900)) * (1 + .02 * i), .22) * swell(.22, .4), 1.3 + .3 * i + (3.1 if i > 1 else 0), .05) for i in range(4)])
    return loop(reverb(drive(x, 1.2), 1.0, .2, tail=False), .8)


# ================================================================ 封癒・紫陽花の煙
@sound('fuuin.ajisai.nigiru', ja='薬包を握りつぶす', en='A packet of powder is crushed', vol=.8)
def _(k):
    s = .5
    x = mix(s, (paper(.30, 13001, 260, 5200), 0, .9), (crunch(.18, 13002), .02, .7), (smack(.12, 13003, 500, 2600, .010), .035, .6))
    return reverb(drive(x, 1.4), .3, .10)


def crunch(s, seed):
    """乾いた粉と紙がつぶれる「くしゃ」"""
    return grains(s, 700, seed, 900, 5200, (.001, .006)) * hit(s, .002, .05)


@sound('fuuin.ajisai.huku', ja='掌の煙を吹く', en='Smoke is blown from an open hand', vol=.9, dist=28)
def _(k):
    s = 1.3
    t = T(s)
    x = tvf(noise(s, 13011, .1), np.interp(t, (0, .1, .6, s), (500, 900, 700, 400)), np.interp(t, (0, .08, .6, s), (1400, 4200, 3000, 1200))) * env(s, (0, 0), (.06, 1), (.50, .8), (.75, .12), (s, 0))
    return reverb(x + bp(noise(s, 13012), 280, 620) * env(s, (0, 0), (.08, .5), (.55, .3), (.8, 0), (s, 0)), .6, .16)


@sound('fuuin.ajisai.saku', ja='煙が紫陽花に咲く', en='The smoke blooms into hydrangeas', dist=36)
def _(k):
    s = 1.7
    g = rng(13021)
    # 小花がひとつずつ開く「ぽ、ぽ、ぽぽぽ」。五音をのぼる
    parts = [(drop(.14, f0, f0 * 1.9, .012, .030), float(t0), float(v)) for f0, t0, v in ((392 * 2 ** (np.array((0, 2, 4, 7, 9))[i % 5] / 12 + (i // 15)) * g.uniform(.99, 1.01), .02 + .60 * (i / 30) ** .8 + g.uniform(0, .02), g.uniform(.25, .7)) for i in range(30))]
    x = mix(s, (moku(.8, 13030, .18), 0, .9), *parts, (suzu(0), .30, .10))
    return reverb(drive(x, 1.2), 1.0, .22)


@sound('fuuin.ajisai.sizuku', ja='花が滴になって落ちる', en='The blossoms fall as raindrops', vol=.8, dist=28)
def _(k):
    s = 2.2
    g = rng(13041)
    x = mix(s, *[(drop(.16, f0, f0 * g.uniform(1.6, 2.4), .008, g.uniform(.012, .04)), float(np.clip(g.normal(.85, .42), .02, 1.9)), float(g.uniform(.15, .65))) for f0 in g.uniform(620, 1700, 46)])
    return reverb(x, 1.0, .24)


# ================================================================ 走馬灯・時戻し
def _mado(k, s=.22):
    """障子の戸が落ちて閉まる「ぱたん」"""
    return mix(s, (wood(.16, 520 + 46 * (k % 3), 9901 + k, .020), 0, 1), (paper(.18, 9911 + k, 90, 2600), 0, .5), (thump(.14, 170, 90, .01, .03), 0, .5))


@sound('doujutsu.soumatou.oriru', ja='大きな灯籠が下り、戸が閉じる', en='A great lantern descends and shuts', dist=40)
def _(k):
    s = 2.2
    x = mix(s, (whoosh(.5, 9921, 240, 1500, .7, .7, .3), 0, .8), (suzu(0), .02, .35), (suzu(1), .30, .5), (thump(.6, 120, 44, .04, .14), .31, 1.1), (wood(.3, 210, 9922, .06), .31, .8),
            *[(_mado(i), .28 + i * .058, .55 + .07 * i) for i in range(6)], (rim(0), .66, .7), (suzu(2), .70, .3))
    return reverb(drive(x, 1.4), 1.1, .18)


@sound('doujutsu.soumatou.tomoru', ja='灯籠に灯がともる', en='The lantern is lit', dist=32)
def _(k):
    s = 2.0
    hi = tvf(noise(.9, 9931, .6), 120, 300 + 2600 * np.exp(-T(.9) / .16)) * hit(.9, .03, .24)
    x = mix(s, (bp(noise(.12, 9932), 2200, 7000) * hit(.12, .006, .03), 0, .5), (hi, .05, .9), (paper(.7, 9933, 40, 3000), .1, .15), *[(koto(f, 1.4, 9934 + i, .5), .10 + .07 * i, .34) for i, f in enumerate((293.7, 440, 587.3, 659.3))])
    return reverb(x, 1.6, .28)


@sound('doujutsu.soumatou.mawaru', ja='四秒の昔が逆さに回る', en='Four seconds wind backwards', vol=.8, dist=48)
def _(k):
    """先に「進む時」を作り、まるごと裏返す。終わりへ向けて音が吸いこまれ、ぴたりと止まる"""
    s = 1.42
    f = mix(s, *[(koto(q, .9, 9941 + i, .7), .04 + .105 * i, .62 - .02 * i) for i, q in enumerate((1174.7, 987.8, 880, 698.5, 587.3, 659.3, 587.3, 440, 349.2, 293.7, 440, 293.7))],
            (whoosh(.7, 9961, 300, 2600, .15, .3, .6), 0, .9), (whoosh(.8, 9962, 200, 1600, .2, .3, .6), .5, .7), (bell(587.3, 1.2, 9963, .5), 0, .5), (paper(1.3, 9964, 60, 4200), .05, .25))
    g = reverb(f, .9, .35, tail=False)[:n(s)][::-1].copy()
    # 風車の「かたかた」。巻き戻しの速さに合わせて、詰まってはゆるむ
    t, a = [], 0.0
    for i in range(int(s * 1000)):
        q = min(1, max(0, (i / 1000 * 20 - 2) / 26))
        a += (.006 + .034 * 6 * q * (1 - q) / 1.5)
        if a >= 1:
            a -= 1
            t.append(i / 1000)
    kata = mix(s, *[(wood(.05, 1500 + 260 * (i % 2), 9971 + i % 7, .007), u, .30) for i, u in enumerate(t)])
    return fade(drive((g * 1.1 + kata) * (.30 + .70 * (T(s) / s) ** 1.4), 1.2), .02, .02)


@sound('doujutsu.soumatou.tomaru', ja='灯籠がことりと止まる', en='The lantern comes to rest', dist=40)
def _(k):
    s = 1.8
    x = mix(s, (thump(.6, 130, 46, .04, .16), 0, 1.1), (wood(.3, 260, 9981, .05), 0, .8), (rim(1), .015, .6), (suzu(0), .02, .6), (suzu(2), .26, .3), (wood(.12, 1500, 9982, .010), .20, .35), (wood(.12, 1500, 9982, .010), .37, .26), (wood(.12, 1500, 9982, .010), .62, .18), (bell(293.7, 1.8, 9983, .42), 0, .34))
    return reverb(drive(x, 1.3), 1.3, .22)


@sound('doujutsu.soumatou.yabureru', ja='紙が破れ、影の人が帰っていく', en='The paper tears and the shadows go home', dist=44)
def _(k):
    s = 3.2
    x = mix(s, (smack(.4, 9991, 500, 5200, .020), 0, .9), (tsuzumi(0, 260), 0, .7), (paper(.5, 9992, 260, 6400), 0, 1.0), (paper(.9, 9993, 120, 4800), .06, .6), (paper(1.4, 9994, 40, 3600), .3, .3), (whoosh(.6, 9995, 260, 2000, .1, .6, .5), 0, .7),
            *[(whoosh(.34, 9996 + i, 500, 1700 - 60 * i, .3, .3, .5), .50 + .13 * i, .16) for i in range(8)], *[(koto(f, 1.9, 9900 + i, .42), .55 + .22 * i, .26) for i, f in enumerate((587.3, 440, 349.2, 293.7, 440))])
    return reverb(drive(x, 1.2), 1.8, .26)


# ================================================================ 枕返し
def sobagara(s, seed, rate=520, lo=900, hi=4200):
    """そば殻が枕の中で、ざらりと鳴る"""
    return grains(s, rate, seed, lo, hi, (.002, .007)) * 1.3 + bp(noise(s, seed + 1, .2), 700, 3000) * .22


def hakoita(s, seed, f=210):
    """漆の箱が、空のまま「こつん」と鳴る"""
    return wood(s, f, seed, .06) + wood(s, f * 2.35, seed + 1, .03) * .5


def kozou_warai(notes, seed, L=.105):
    """鼻にかかった、いたずらな笑い。言葉は無い"""
    s = notes[-1][0] + .5
    return mix(s, *[(voice(L * q, glide(L * q, f * 1.12, f * .86, .05), ((760, 1), (1850, .9), (3300, .45)), seed + i, .45, .5) * swell(L * q, .22, 1, 1.5), t, a) for i, (t, f, a, q) in enumerate(notes)])


@sound('doujutsu.makuragaeshi.awaseru', ja='目が合う', en='Eyes meet', dist=28)
def _(k):
    s = 1.3
    return reverb(mix(s, (bell(1174.7, 1.1, 9801, .5), .0, .5), (bell(880, 1.1, 9802, .5), .10, .4), (sine(glide(.5, 90, 58, .2)) * env(.5, (0, 0), (.03, 1), (.5, 0)), .02, .9), (whoosh(.22, 9803, 700, 3600, .7, .4, .4), 0, .35), (smack(.10, 9804, 500, 2600, .010), .30, .5)), 1.4, .28)


@sound('doujutsu.makuragaeshi.deru', ja='枕がぽよんと立つ', en='A pillow pops up', dist=40)
def _(k):
    s = 1.3
    t = T(.62)
    poyon = np.sin(2 * np.pi * np.cumsum(170 + 150 * np.clip(t / .07, 0, 1) + 46 * np.sin(2 * np.pi * 11 * t) * np.exp(-t / .22)) / SR) * env(.62, (0, 0), (.01, 1), (.62, 0)) ** 1.6
    return reverb(drive(mix(s, (thump(.4, 150, 58, .03, .09), 0, .9), (poyon, .01, .8), (hakoita(.3, 9811), .03, .8), (sobagara(.5, 9813) * env(.5, (0, 0), (.02, 1), (.5, 0)), .02, .5), (sobagara(.3, 9815) * env(.3, (0, 0), (.02, 1), (.3, 0)), .24, .3)), 1.3), .8, .16)


@sound('doujutsu.makuragaeshi.warau', ja='小僧がくすくす笑う', en='An imp snickers', dist=32)
def _(k):
    return reverb(drive(kozou_warai([(.0, 540, .6, .8), (.11, 580, .7, .8), (.22, 560, .6, .8), (.36, 640, .8, 1.0)], 9820), 1.4), .5, .14)


@sound('doujutsu.makuragaeshi.kaesu', ja='「ぱたん」。天地が返る', en='Flip! The world turns over', dist=72)
def _(k):
    s = 2.0
    t = T(1.1)
    # 落ちていくはずの音が、上へ昇る
    noboru = np.sin(2 * np.pi * np.cumsum(110 * 2 ** (t / 1.1 * 2.4)) / SR) * env(1.1, (0, 0), (.1, .7), (.8, 1), (1.1, 0)) * .5
    x = mix(s, (smack(.3, 9830, 240, 3200, .022), 0, 1.2), (thump(.6, 170, 50, .03, .12), 0, 1.1), (hakoita(.4, 9831, 180), .005, 1.0), (sobagara(.7, 9833) * env(.7, (0, 0), (.01, 1), (.7, 0)), 0, .6), (noboru, .10, .7), (whoosh(1.1, 9834, 200, 3000, .85, .8, .3), .10, .8), (grains(1.0, 70, 9835, 400, 2600, (.004, .014)) * np.linspace(1, .2, n(1.0)), .06, .35))
    return reverb(drive(x, 1.4), 1.2, .2)


@sound('doujutsu.makuragaeshi.kerakera', ja='小僧が笑い転げる', en='The imp howls with laughter', dist=40)
def _(k):
    l = [(.0, 620, .8, 1.1), (.13, 690, 1, 1.1), (.26, 720, 1, 1.1), (.39, 700, 1, 1.1), (.52, 650, .9, 1.1), (.65, 590, .8, 1.1), (.86, 700, .8, 1.2), (1.0, 640, .7, 1.2), (1.15, 560, .5, 1.3)]
    return reverb(drive(kozou_warai(l, 9840), 1.6) + 0, .8, .18)


@sound('doujutsu.makuragaeshi.ten', ja='空の畳に落ちる', en='Landing on the sky', dist=56)
def _(k):
    s = 1.4
    return reverb(drive(mix(s, (thump(.5, 200, 70, .02, .08), 0, 1.1), (smack(.3, 9850, 180, 1800, .030), 0, 1.0), (straw_(.5, 9851), .02, .5), (rim(0), .01, .3)), 1.5), 1.6, .30)


def straw_(s, seed):
    return grains(s, 260, seed, 1800, 6400, (.002, .006)) * env(s, (0, 1), (s, 0))


@sound('doujutsu.makuragaeshi.modosu', ja='もう一度「ぱたん」', en='Flip! And back again', dist=72)
def _(k):
    s = 1.2
    t = T(.62)
    otiru = np.sin(2 * np.pi * np.cumsum(560 * 2 ** (-t / .62 * 2.6)) / SR) * env(.62, (0, 0), (.05, .7), (.5, 1), (.62, 0)) * .5
    return reverb(drive(mix(s, (smack(.3, 9860, 260, 3400, .020), 0, 1.2), (thump(.5, 180, 56, .03, .10), 0, 1.0), (hakoita(.4, 9861, 196), .005, 1.0), (sobagara(.5, 9863) * env(.5, (0, 0), (.01, 1), (.5, 0)), 0, .5), (otiru, .06, .7), (whoosh(.5, 9864, 300, 2800, .85, .8, .2), .05, .7)), 1.4), .8, .16)


@sound('doujutsu.makuragaeshi.otiru', ja='地面へ真っ逆さま', en='Down to the real ground', dist=72)
def _(k):
    s = 2.0
    return reverb(drive(mix(s, (thump(.9, 170, 38, .03, .18), 0, 1.4), (smack(.4, 9870, 120, 2200, .036), 0, 1.0), (rumble_(.9, 9871), .01, .7), (grains(1.1, 120, 9872, 260, 2200, (.004, .016)) * np.exp(-T(1.1) / .35), .03, .6)), 1.6), 1.1, .18)


def rumble_(s, seed):
    return bp(noise(s, seed, 1), 50, 340) * np.exp(-T(s) / .22) * 1.6


@sound('doujutsu.makuragaeshi.hikkomu', ja='どろんと引っこむ', en='The imp vanishes', dist=36)
def _(k):
    s = 1.1
    return reverb(mix(s, (whoosh(.4, 9880, 260, 1700, .25, .5, .5), 0, 1.0), (thump(.3, 210, 90, .03, .06), 0, .6), (sobagara(.5, 9881) * env(.5, (0, 0), (.02, 1), (.5, 0)), .02, .4), (kozou_warai([(.0, 600, .6, .8), (.10, 560, .5, .8)], 9883), .16, .35)), .8, .2)


# ================================================================ 武具尽くし
def yaiba(s, f, seed, tau=.35, amp=1.0):
    """鋼の鳴り: 高く澄んで、わずかにうなる"""
    return modes(s, f * np.array([1, 1.006, 2.63, 4.21, 5.9, 8.3]), tau * np.array([1, .9, .6, .4, .28, .18]), [.8, .6, .6, .4, .3, .2], seed) * amp + hp(noise(s, seed + 1), 4200) * np.exp(-T(s) / .008) * .5


@sound('kuchiyose.bugudzukushi.nageru', ja='巻物が渦を巻いて立ちのぼる', en='A scroll spirals upward', dist=48)
def _(k):
    s = 1.6
    kami = paper(1.3, 9901, 150, 4200) * env(1.3, (0, 0), (.08, .6), (.5, 1), (1.1, .5), (1.3, 0)) * wobble(1.3, 9, .5, 9902)
    return reverb(drive(mix(s, (wood(.3, 640, 9903, .05), 0, .8), (smack(.2, 9904, 400, 3000, .02), .01, .7), (kami, .04, 1.2), (whoosh(1.2, 9905, 260, 2600, .6, .7, .5), .04, 1.0), (whoosh(.5, 9906, 400, 2800, .5, .4, .5), .5, .5)), 1.2), .9, .18)


@sound('kuchiyose.bugudzukushi.naru', ja='墨の字が武具になる', en='Ink becomes steel', dist=48)
def _(k):
    s = 1.7
    r = np.random.default_rng(9910)
    # 字がにじんで「ぽっ」、鋼が「しゃん」。だんだん詰まる
    e = [(.02 + .045 * i * (1 - .004 * i)) for i in range(20)]
    return reverb(drive(mix(s, *[(thump(.14, 330 - 6 * i, 150, .02, .03), t, .42) for i, t in enumerate(e)], *[(yaiba(.5, 1500 + 260 * (i * 5 % 7) + 120 * r.random(), 9911 + 2 * i, .10), t + .12, .20 + .008 * i) for i, t in enumerate(e)]), 1.3), 1.2, .24)


@sound('kuchiyose.bugudzukushi.sorou', ja='切っ先がそろう', en='Twenty points turn as one', dist=56)
def _(k):
    s = 1.8
    return reverb(drive(mix(s, *[(yaiba(1.2, f, 9960 + i, .32), .012 * i, .30) for i, f in enumerate((880, 1174.7, 1318.5, 1760, 2349.3))], (whoosh(.34, 9966, 500, 3600, .7, .4, .5), 0, .9), (tsuzumi(0, 260), .10, .7)), 1.3), 1.6, .30)


@sound('kuchiyose.bugudzukushi.hanatu', ja='武具が飛ぶ', en='A weapon flies', dist=48, var=3)
def _(k):
    s = .7
    return reverb(mix(s, (whoosh(.42, 9970 + k, 380 + 60 * k, 3000 + 300 * k, .32, .5, .5), 0, 1.0), (yaiba(.4, 1900 + 230 * k, 9973 + k, .07), 0, .16)), .5, .12)


@sound('kuchiyose.bugudzukushi.sasaru', ja='武具が地面に突き立つ', en='A weapon bites the earth', dist=56, var=3)
def _(k):
    s = .9
    fu = np.sin(2 * np.pi * (26 + 4 * k) * T(.5)) * .5 + .5
    return reverb(drive(mix(s, (thump(.3, 190 - 14 * k, 70, .02, .05), 0, 1.1), (smack(.12, 9980 + k, 300, 2600, .012), 0, .8), (yaiba(.5, 760 + 170 * k, 9983 + k, .16) * fu, .01, .42), (grains(.4, 90, 9986 + k, 300, 2400, (.003, .012)) * np.exp(-T(.4) / .12), .01, .4)), 1.4), .6, .14)


@sound('kuchiyose.bugudzukushi.nuku', ja='武具を引き抜く', en='Wrenching a weapon free', dist=36)
def _(k):
    s = 1.0
    suru = bp(noise(.22, 9990), 2400, 7800) * env(.22, (0, 0), (.05, .6), (.18, 1), (.22, 0))
    return reverb(drive(mix(s, (grains(.2, 160, 9991, 300, 2000, (.004, .014)), 0, .6), (suru, .05, .8), (yaiba(.8, 1320, 9992, .30), .20, .45), (whoosh(.3, 9994, 300, 2200, .6, .4, .4), .16, .6)), 1.3), .8, .18)


@sound('kuchiyose.bugudzukushi.yoko', ja='大きく薙ぐ', en='A sweeping cut', dist=56)
def _(k):
    s = 1.4
    return reverb(drive(mix(s, (whoosh(.5, 9998, 220, 3800, .30, .9, .6), 0, 1.4), (yaiba(1.0, 990, 10000, .30), .06, .40), (thump(.4, 150, 54, .02, .08), .04, .8), (smack(.2, 10002, 500, 3600, .016), .05, .6)), 1.6), .9, .2)


@sound('kuchiyose.bugudzukushi.tuki', ja='一直線に突く', en='A piercing thrust', dist=56)
def _(k):
    s = 1.3
    return reverb(drive(mix(s, (whoosh(.26, 10005, 600, 5200, .22, .5, .7), 0, 1.3), (thump(.4, 230, 62, .015, .07), .02, 1.0), (yaiba(.9, 1560, 10006, .24), .03, .42), (whoosh(.7, 10008, 300, 1500, .1, .6, .5), .05, .6)), 1.6), .9, .2)


@sound('kuchiyose.bugudzukushi.uti', ja='大地を割る', en='Splitting the ground', dist=72)
def _(k):
    s = 2.0
    return reverb(drive(mix(s, (thump(.9, 160, 36, .03, .18), 0, 1.4), (smack(.3, 10010, 160, 2600, .026), 0, 1.0), (yaiba(.9, 520, 10011, .26), .005, .42), (rumble_(.9, 10013), .01, .8), (grains(1.1, 150, 10014, 260, 2400, (.004, .016)) * np.exp(-T(1.1) / .32), .03, .7)), 1.7), 1.1, .2)


@sound('kuchiyose.bugudzukushi.kaeru', ja='武具が字に戻り、巻物が閉じる', en='Steel turns to ink and the scroll closes', dist=40)
def _(k):
    s = 2.0
    r = np.random.default_rng(10020)
    return reverb(mix(s, *[(yaiba(.4, 2500 - 60 * i, 10021 + i, .08)[::-1] * .8, .02 + .05 * i, .16) for i in range(12)], *[(drop_(.12, 500 + 40 * (i * 3 % 7)), .2 + .06 * i, .22) for i in range(12)], (paper(.8, 10040, 130, 4600), .55, .8), (wood(.2, 820, 10041, .03), 1.22, .7), (wood(.2, 620, 10042, .04), 1.34, .5)), 1.0, .22)


def drop_(s, f):
    t = T(s)
    return np.sin(2 * np.pi * np.cumsum(f * (1 + .8 * np.clip(t / .03, 0, 1))) / SR) * np.exp(-t / .03)


# ================================================================ 千糸の手毬
def tuku_(f, seed, omo):
    """手毬が地につく: 綿と糸の柔らかい腹、中の小さな鈴。omo=重さ 0..1"""
    s = 1.0 + .5 * omo
    fuwa = lp(noise(.14, seed), 1100 - 300 * omo) * np.exp(-T(.14) / .028)
    suzu = [(bell(3100 + 420 * i - 700 * omo, .5, seed + 3 + i, .09), .012 + .019 * i, .11 - .03 * omo) for i in range(4)]
    return reverb(drive(mix(s, (thump(.34, f * 1.5, f, .018, .07 + .06 * omo), 0, 1.0), (fuwa, 0, .9), (thump(.7, 120, 46, .03, .15), 0, 1.0 * omo), (smack(.12, seed + 1, 240, 1500, .02), 0, .5 * omo), *suzu), 1.2 + .4 * omo), .8, .16)


def itomaki(s, seed, r0, r1):
    """糸が走る: 細い擦れが、だんだん速くなる「しゅるしゅる」"""
    t = T(s)
    f = np.cumsum(r0 + (r1 - r0) * t / s) / SR
    return bp(noise(s, seed), 1800, 7200) * (.25 + .75 * (.5 + .5 * np.sin(2 * np.pi * f)) ** 2) + bp(noise(s, seed + 1), 700, 1800) * .35


for _n, _f, _o, _ja, _en in (('ten', 246, 0, 'てん', 'Ten'), ('tenn', 185, .35, 'てん、と毬が太る', 'Ten, and the ball swells'), ('tenten', 104, 1, 'どん、と毬が据わる', 'Ten. The ball lands like a boulder')):
    def _(k, f=_f, o=_o, n=_n):
        s = 1.5
        ma = itomaki(.42, 10100 + int(f), 14, 40) * env(.42, (0, 0), (.06, .8), (.3, .9), (.42, 0))
        return mix(s + .8, (tuku_(f, 10110 + int(f), o), 0, 1), (reverb(ma, .5, .1), .05, .24 + .22 * o))
    sound('ninpo.senshi_temari.' + _n, ja=_ja, en=_en, dist=32 + 24 * _o)(_)


@sound('ninpo.senshi_temari.keru', ja='毬を蹴り抜く', en='The ball is kicked away', dist=64)
def _(k):
    s = 1.4
    return reverb(drive(mix(s, (thump(.5, 210, 58, .02, .11), 0, 1.3), (smack(.2, 10140, 300, 3200, .018), 0, .9), (whoosh(.7, 10141, 240, 2600, .12, .8, .5), .02, 1.1), (itomaki(.6, 10142, 40, 16) * env(.6, (0, 0), (.04, 1), (.6, 0)), .03, .4), (bell(2600, .5, 10144, .10), .02, .10)), 1.5), .9, .18)


@sound('ninpo.senshi_temari.hazumu', ja='手毬が弾む', en='The temari bounces', dist=56, var=3)
def _(k):
    return tuku_(128 + 9 * k, 10150 + 8 * k, .75)


@sound('ninpo.senshi_temari.hodokeru', ja='千本の糸がほどける', en='A thousand threads come undone', dist=64)
def _(k):
    s = 1.6
    pin = [(koto(f, .7, 10180 + i, .8), .016 * i, .26) for i, f in enumerate((1318.5, 1174.7, 987.8, 880, 659.3))]
    return reverb(drive(mix(s, (thump(.4, 190, 70, .02, .08), 0, 1.0), (paper(.5, 10170, 260, 5200) * env(.5, (0, 0), (.02, 1), (.5, 0)), 0, .7), (itomaki(1.2, 10171, 18, 46) * env(1.2, (0, 0), (.05, 1), (.7, .8), (1.2, 0)), .02, .8), *pin), 1.3), 1.0, .2)


@sound('ninpo.senshi_temari.maku', ja='糸が敵を独楽のように回す', en='Threads spin the foe like a top', dist=56)
def _(k):
    s = 1.5
    t = T(1.35)
    un = np.sin(2 * np.pi * np.cumsum(70 + 190 * (t / 1.35) ** 1.4) / SR) * (.5 + .5 * np.sin(2 * np.pi * np.cumsum(7 + 20 * t / 1.35) / SR))
    return reverb(drive(mix(s, (itomaki(1.35, 10190, 10, 44) * env(1.35, (0, 0), (.2, .7), (1.1, 1), (1.35, 0)), 0, .9), (un * env(1.35, (0, 0), (.3, .5), (1.15, 1), (1.35, 0)), 0, .34), (whoosh(1.3, 10192, 200, 2400, .8, .7, .5), 0, .8)), 1.3), .9, .18)


@sound('ninpo.senshi_temari.kiku', ja='空に菊をかがる', en='A chrysanthemum is stitched on the sky', dist=80)
def _(k):
    s = 2.0
    yo = (293.7, 311.1, 392, 440, 466.2, 587.3, 622.3, 784, 880, 932.3, 1174.7, 1244.5, 1568, 1760)
    # 箏のかき上げ。一段ごとに一音、終わりは二音で締める
    g = [(koto(f, 1.3, 10200 + i, .72), .042 * i, .30 + .012 * i) for i, f in enumerate(yo)]
    return reverb(mix(s, *g, (koto(293.7, 1.6, 10220, .6), .60, .55), (koto(587.3, 1.6, 10221, .7), .605, .45), (itomaki(.62, 10222, 30, 60) * env(.62, (0, 0), (.1, .6), (.56, 1), (.62, 0)), 0, .30)), 1.8, .28)


@sound('ninpo.senshi_temari.hajikeru', ja='大輪が弾けて糸が舞う', en='The great flower bursts into thread', dist=96)
def _(k):
    s = 2.6
    r = np.random.default_rng(10230)
    tiri = [(koto(1174.7 * 2 ** (r.integers(0, 6) * 2 / 12), .5, 10240 + i, .9), .12 + .07 * i + .05 * r.random(), .12 * (1 - i / 20)) for i in range(16)]
    return reverb(drive(mix(s, (thump(.9, 170, 40, .03, .2), 0, 1.4), (smack(.3, 10231, 200, 4200, .03), 0, 1.0), (tsuzumi(0, 220), 0, .9), (whoosh(1.0, 10232, 300, 3200, .06, .8, .5), 0, .9), (paper(1.6, 10233, 190, 6200) * np.exp(-T(1.6) / .5), .04, .8), *tiri), 1.4), 1.6, .26)


# ================================================================ 逆さ井戸
def oke_(s, seed, f=300):
    """木の桶がぶつかる「こん」。中が空洞"""
    return modes(s, f * np.array([1, 1.62, 2.41, 3.7]), np.array([.10, .07, .045, .03]), [1, .7, .5, .3], seed) + smack(s, seed + 1, 300, 2600, .010) * .6


def toppun(s, f, seed, omo=1.0):
    """深い水に物が落ちる「とぷん」。井戸の中なので、あとが長い"""
    t = T(s)
    a = np.sin(2 * np.pi * np.cumsum(f * (1 + 1.5 * np.clip(t / .11, 0, 1) ** 2)) / SR) * np.exp(-t / .10)
    b = np.zeros_like(a)
    n = int(.13 * SR)
    b[n:] = (np.sin(2 * np.pi * np.cumsum(f * 1.8 * (1 + .9 * np.clip(t / .06, 0, 1))) / SR) * np.exp(-t / .055))[:-n]
    return a * omo + b * .6 + lp(noise(s, seed), 1400) * np.exp(-t / .07) * .35


def ido_hibiki(x, s, wet=.42):
    """石の井筒の響き: 低い筒鳴りが付く"""
    return reverb(x + bp(x, 180, 420) * .5, s, wet)


@sound('doujutsu.sakasaido.aku', ja='空に井戸が組み上がる', en='A well assembles itself in the sky', dist=80)
def _(k):
    s = 2.6
    r = np.random.default_rng(10300)
    isi = []
    for i in range(6):
        t = .15 + 1.5 * i / 20
        isi += [(thump(.4, 150 - 9 * i, 58, .02, .07), t, .8), (grains(.3, 120, 10301 + 3 * i, 200, 1500, (.004, .014)) * np.exp(-T(.3) / .09), t, .8), (smack(.1, 10302 + 3 * i, 300, 1800, .012), t, .5)]
    un = np.sin(2 * np.pi * 55 * T(2.2)) * env(2.2, (0, 0), (.5, .5), (1.4, .7), (2.2, 0)) * wobble(2.2, 5, .4, 10340)
    return ido_hibiki(drive(mix(s, *isi, (un, 0, .55), (whoosh(1.0, 10341, 120, 900, .8, .8, .3), 0, .7), (wood(.4, 330, 10342, .06), .64, .8), (wood(.4, 260, 10343, .07), .76, .8), (toppun(.8, 170, 10344), 1.1, .5)), 1.4), 2.0, .34)


@sound('doujutsu.sakasaido.tsurube', ja='釣瓶が落ちてくる', en='The bucket drops', dist=56)
def _(k):
    s = 1.3
    t = T(.6)
    kara = np.zeros(int(.6 * SR))
    x = 0
    i = 0
    while x < .5:      # 滑車が「からから」
        q = oke_(.07, 10350 + i, 900 + 60 * (i % 3)) * .5
        n = int(x * SR)
        kara[n:n + len(q)] += q[:len(kara) - n]
        x += .062 - .0024 * i
        i += 1
    kisi = np.sin(2 * np.pi * np.cumsum(620 + 130 * np.sin(2 * np.pi * 7 * t)) / SR) * env(.6, (0, 0), (.05, .5), (.4, .3), (.6, 0)) * (.5 + .5 * np.sin(2 * np.pi * 31 * t))
    return ido_hibiki(drive(mix(s, (kara, 0, .9), (kisi, 0, .16), (whoosh(.4, 10380, 300, 1600, .6, .6, .4), .02, .6), (oke_(.4, 10381, 290), .30, 1.0)), 1.2), 1.1, .26)


@sound('doujutsu.sakasaido.karamu', ja='綱が胴に巻きつく', en='Rope cinches tight', dist=40)
def _(k):
    s = .9
    return reverb(drive(mix(s, (oke_(.3, 10390, 250), 0, .9), (paper(.3, 10391, 240, 2600) * env(.3, (0, 0), (.02, 1), (.3, 0)), .03, .8), (thump(.2, 170, 90, .02, .04), .12, .8), (grains(.25, 130, 10392, 500, 2600, (.003, .010)), .10, .5)), 1.4), .7, .16)


@sound('doujutsu.sakasaido.nomu', ja='空の水に「とぷん」と沈む', en='Swallowed by the water overhead', dist=64)
def _(k):
    s = 1.8
    return ido_hibiki(mix(s, (toppun(1.0, 118, 10400), 0, 1.2), (toppun(.6, 260, 10401, .6), .20, .4), *[(drop(.14, 900 + 130 * (i * 5 % 7), 1500 + 160 * (i * 3 % 5), 0, .03, 10402 + i), .30 + .11 * i, .16 * (1 - i / 9)) for i in range(8)]), 2.2, .46)


@sound('doujutsu.sakasaido.afure', ja='井戸があふれる', en='The well overflows', dist=96)
def _(k):
    s = 2.4
    t = T(2.0)
    goo = lp(noise(2.0, 10420), 900) * env(2.0, (0, 0), (.22, .5), (.30, 1.2), (.9, .8), (2.0, 0))
    siro = hp(noise(2.0, 10421), 1600) * env(2.0, (0, 0), (.24, .2), (.34, .8), (1.0, .4), (2.0, 0))
    boko = sum(np.sin(2 * np.pi * np.cumsum(f * (1 + .5 * np.sin(2 * np.pi * r_ * t + p))) / SR) for f, r_, p in ((82, 5.1, 0), (117, 7.3, 1), (61, 3.7, 2))) * env(2.0, (0, 0), (.12, 1), (.6, .5), (2.0, 0))
    return ido_hibiki(drive(mix(s, (goo, 0, 1.4), (siro, 0, .6), (boko, 0, .34), (thump(.5, 120, 44, .05, .12), .24, 1.0)), 1.6), 1.7, .3)


@sound('doujutsu.sakasaido.utu', ja='水の柱が地を打つ', en='A pillar of water strikes the earth', dist=112)
def _(k):
    s = 2.8
    return reverb(drive(mix(s, (thump(1.1, 130, 32, .04, .26), 0, 1.6), (lp(noise(2.2, 10430), 1300) * np.exp(-T(2.2) / .42), 0, 1.7), (bp(noise(2.2, 10431), 1200, 4600) * env(2.2, (0, 0), (.02, 1), (.3, .4), (2.2, 0)), .01, .34), (smack(.3, 10432, 200, 3600, .03), 0, 1.0), (grains(1.6, 90, 10433, 700, 3800, (.004, .012)) * np.exp(-T(1.6) / .5), .22, .5)), 1.7), 1.6, .24)


@sound('doujutsu.sakasaido.tojiru', ja='井戸が閉じる', en='The well closes', dist=56)
def _(k):
    s = 2.0
    return ido_hibiki(mix(s, *[(thump(.3, 120 + 10 * i, 60, .02, .05), .02 + .12 * i, .5 * (1 - .1 * i)) for i in range(5)], (wood(.4, 300, 10440, .08), .70, .5), (toppun(.6, 420, 10441, .5), .92, .4)), 2.0, .42)


# ================================================================ 縛鎖陣
def jara(s, seed, rate, f=900, kurai=1.0, r0=1.0, r1=1.0):
    """重い鎖の「じゃらら」。輪と輪が打ち合う短い鋼の粒。r0→r1 で詰まり方が変わる"""
    r = np.random.default_rng(seed)
    n = int(s * SR)
    o = np.zeros(n + SR)
    x = 0.0
    i = 0
    while x < s:
        w = f * r.uniform(.72, 1.5)
        g = modes(.16, w * np.array([1, 1.47, 2.09, 2.9, 4.1]), np.array([.045, .034, .024, .016, .010]) * kurai, [1, .8, .7, .5, .35], seed + 7 * i % 97)
        k = int(x * SR)
        o[k:k + len(g)] += g * r.uniform(.35, 1.0)
        x += r.exponential(1 / (rate * (r0 + (r1 - r0) * x / s))) + .004
        i += 1
    return o[:n]


@sound('fuuin.bakusajin.kaku', ja='大筆が地面を走る', en='A great brush races over the ground', dist=56)
def _(k):
    s = 1.3
    f1 = bp(noise(.42, 10500), 500, 3000) * env(.42, (0, 0), (.05, .8), (.34, 1), (.42, 0)) * wobble(.42, 22, .5, 10501)
    f2 = bp(noise(.26, 10502), 700, 3800) * env(.26, (0, 0), (.03, 1), (.26, 0))
    return reverb(drive(mix(s, (f1, 0, 1.1), (f2, .26, .8), (f2 * .9, .34, .7), (thump(.5, 150, 58, .02, .09), .44, 1.2), (tsuzumi(1, 200), .44, .7), (smack(.14, 10503, 260, 2200, .018), .44, .6)), 1.3), .9, .18)


@sound('fuuin.bakusajin.deru', ja='地の底から鎖が躍り出る', en='Chains erupt from the earth', dist=80)
def _(k):
    s = 1.7
    return reverb(drive(mix(s, (thump(.7, 130, 38, .04, .16), 0, 1.3), (jara(.75, 10510, 46, 760, 1.2, .8, 1.5), .02, .9), (jara(.6, 10530, 34, 1250, .9), .10, .45), (grains(.5, 160, 10550, 260, 2000, (.004, .016)) * np.exp(-T(.5) / .16), 0, .7), (whoosh(.7, 10551, 160, 1500, .5, .8, .4), .02, .8)), 1.6), 1.1, .2)


@sound('fuuin.bakusajin.karamu', ja='鎖が一斉に落ちて巻きつく', en='Eight chains fall and coil', dist=80)
def _(k):
    s = 1.6
    return reverb(drive(mix(s, (whoosh(.26, 10560, 260, 2600, .75, .6, .5), 0, .9), (jara(.5, 10561, 70, 820, 1.1, 1.4, .6), .10, 1.1), (thump(.5, 170, 52, .02, .09), .13, 1.1), (metal(.9, 210, 10580, .30, .8), .13, .5), (jara(.5, 10590, 20, 1100, .8, 1, .3), .5, .35)), 1.6), 1.0, .2)


@sound('fuuin.bakusajin.hiku', ja='鎖が「ぎりっ」と引かれる', en='The chains wrench tight', dist=72)
def _(k):
    s = 1.5
    t = T(.34)
    kiri = np.sign(np.sin(2 * np.pi * np.cumsum(58 + 210 * t / .34) / SR)) * bp(noise(.34, 10600), 700, 3200) * env(.34, (0, 0), (.04, 1), (.26, .8), (.34, 0))
    return reverb(drive(mix(s, (jara(.26, 10601, 90, 980, .8), 0, .8), (kiri, .02, .7), (metal(1.0, 165, 10620, .36, .9), .15, .85), (thump(.5, 150, 48, .02, .10), .15, 1.2), (smack(.12, 10621, 500, 3800, .012), .15, .6)), 1.8), 1.0, .2)


@sound('fuuin.bakusajin.kisimu', ja='張りつめた鎖が軋む', en='Taut iron groans', dist=40, var=2)
def _(k):
    s = 1.3
    t = T(.9)
    f = 190 + 40 * k + 60 * np.sin(2 * np.pi * (1.6 + .5 * k) * t)
    g = np.sin(2 * np.pi * np.cumsum(f) / SR) * (.5 + .5 * np.sin(2 * np.pi * np.cumsum(34 + 16 * np.sin(2 * np.pi * 2.2 * t)) / SR)) ** 3
    return reverb(drive(mix(s, (bp(g + .4 * noise(.9, 10630 + k) * np.abs(g), 260, 3400) * env(.9, (0, 0), (.2, 1), (.7, .6), (.9, 0)), 0, .9), (jara(.5, 10632 + k, 12, 1100, .9), .3, .4)), 1.5), .9, .2)


@sound('fuuin.bakusajin.turu', ja='鎖が天へ張る', en='The chains snap skyward', dist=80)
def _(k):
    s = 1.4
    return reverb(drive(mix(s, (jara(.4, 10640, 90, 1050, .9, .8, 1.8), 0, 1.0), (whoosh(.5, 10660, 220, 2900, .5, .7, .6), 0, 1.0), (metal(1.0, 247, 10661, .34, 1.0), .22, .8), (metal(1.0, 370, 10662, .26, .9), .23, .4)), 1.5), 1.0, .22)


@sound('fuuin.bakusajin.otosu', ja='縛ったまま地へ叩きつける', en='Slammed down in irons', dist=104)
def _(k):
    s = 2.2
    return reverb(drive(mix(s, (thump(1.0, 145, 34, .03, .22), 0, 1.6), (smack(.3, 10670, 180, 3000, .028), 0, 1.1), (metal(1.4, 110, 10671, .5, .8), .005, .8), (jara(.9, 10672, 60, 700, 1.3, 1.6, .3), .01, .9), (rumble_(.9, 10690), 0, .8), (grains(1.1, 150, 10691, 260, 2400, (.004, .016)) * np.exp(-T(1.1) / .3), .03, .7)), 1.8), 1.3, .22)


@sound('fuuin.bakusajin.toku', ja='鎖が墨に戻ってほどける', en='Iron melts back to ink', dist=48)
def _(k):
    s = 1.6
    return reverb(mix(s, (jara(.9, 10700, 40, 900, .9, 1.6, .2) * env(.9, (0, 1), (.9, .1)), 0, .7), *[(drop(.13, 420 + 50 * (i * 3 % 7), 900 + 60 * (i * 5 % 6), 0, .03, 10720 + i), .12 + .07 * i, .24 * (1 - i / 14)) for i in range(11)], (whoosh(.7, 10731, 200, 1400, .2, .6, .4), .06, .5)), 1.0, .24)


# ================================================================ 鉄山
@sound('taijutsu.tetsuzan.tame', ja='背に山がせり上がる', en='A mountain heaves up behind', dist=72, var=3)
def _(k):
    s = 1.5
    return reverb(drive(mix(s, (thump(.8, 104, 30, .05, .22), 0, 1.3), (grains(.7, 120, 10800 + k, 160, 1300, (.006, .024)) * np.exp(-T(.7) / .22), .01, .9), (rumble_(.9, 10810 + k), 0, .9), (bp(noise(.5, 10820 + k), 90, 420) * env(.5, (0, 0), (.06, 1), (.5, 0)), 0, .8), (metal(1.0, 78, 10830 + k, .4, .5), .02, .35)), 1.7), 1.1, .2)


@sound('taijutsu.tetsuzan.fumu', ja='地を踏み鳴らす', en='A stamp that cracks the earth', dist=56)
def _(k):
    s = 1.1
    return reverb(drive(mix(s, (whoosh(.22, 10850, 180, 1600, .7, .6, .5), 0, .9), (thump(.5, 165, 46, .02, .09), .10, 1.4), (smack(.14, 10851, 220, 2600, .016), .10, .9), (grains(.4, 120, 10852, 260, 2200, (.003, .012)) * np.exp(-T(.4) / .12), .11, .5)), 1.7), .8, .16)


@sound('taijutsu.tetsuzan.butukaru', ja='山ごとぶつかる', en='The mountain slams home', dist=120)
def _(k):
    s = 2.6
    return reverb(drive(mix(s, (thump(1.2, 150, 30, .03, .28), 0, 1.7), (thump(.4, 260, 70, .012, .06), 0, 1.0), (smack(.30, 10860, 160, 3200, .030), 0, 1.2), (metal(2.0, 82, 10861, .8, .7), .004, .9), (metal(1.4, 123, 10862, .5, .6), .006, .5), (tsuzumi(0, 96), 0, .7), (rumble_(1.3, 10863), .02, 1.0), (grains(1.2, 150, 10864, 180, 1900, (.005, .022)) * np.exp(-T(1.2) / .34), .03, .8), (whoosh(.8, 10865, 140, 1900, .10, .7, .6), .02, .7)), 2.0), 1.4, .22)


@sound('taijutsu.tetsuzan.nami', ja='山並みが地を走る', en='Peaks burst across the ground', dist=88)
def _(k):
    s = 1.8
    o = [(mix(.7, (thump(.4, 130 - 9 * i, 44, .02, .08), 0, 1), (grains(.4, 130, 10880 + i, 260, 2200, (.004, .015)) * np.exp(-T(.4) / .12), 0, .8), (smack(.1, 10890 + i, 260, 2400, .012), 0, .5)), .03 + .0575 * i, 1.0 - .11 * i) for i in range(5)]
    return reverb(drive(mix(s, *o, (whoosh(.7, 10899, 160, 1700, .2, .7, .5), 0, .7)), 1.6), 1.0, .2)


@sound('taijutsu.tetsuzan.kabe', ja='壁を突き破る', en='Crashing through a wall', dist=88, var=2)
def _(k):
    s = 1.6
    return reverb(drive(mix(s, (thump(.6, 190, 54, .018, .10), 0, 1.3), (smack(.22, 10910 + k, 280, 4200, .022), 0, 1.1), (grains(1.1, 190, 10920 + k, 320, 3200, (.003, .014)) * np.exp(-T(1.1) / .28), .02, 1.0), (wood(.3, 190 + 30 * k, 10930 + k), .01, .5)), 1.8), 1.0, .2)


# ================================================================ 天墜
def kinu(s, seed, lo=900, hi=5200, hata=9.0, tuyo=.7):
    """大きな絹がはためく。風に打たれるたび「ばさっ」"""
    t = T(s)
    r = np.random.default_rng(seed)
    f = np.cumsum(hata * (1 + .35 * np.sin(2 * np.pi * .9 * t + r.uniform(0, 6)))) / SR
    g = np.abs(np.sin(np.pi * f)) ** 6
    return bp(noise(s, seed), lo, hi) * (1 - tuyo + tuyo * g * 1.8) + .5 * bp(noise(s, seed + 1), 180, 700) * g


@sound('taijutsu.tentsui.kagamu', ja='地が軋むほど沈む', en='The ground groans under a crouch', dist=48)
def _(k):
    s = .9
    return reverb(drive(mix(s, (whoosh(.34, 10950, 120, 900, .7, .7, .4), 0, .9), (grains(.4, 70, 10951, 180, 1200, (.006, .02)) * env(.4, (0, .2), (.3, 1), (.4, .3)), 0, .8), (thump(.4, 96, 50, .03, .08), .04, .7)), 1.4), .8, .16)


@sound('taijutsu.tentsui.tobu', ja='地を割って天へ跳ぶ', en='Leaping skyward off broken ground', dist=88)
def _(k):
    s = 1.8
    return reverb(drive(mix(s, (thump(.7, 170, 40, .025, .14), 0, 1.4), (smack(.2, 10960, 220, 3200, .02), 0, .9), (whoosh(1.0, 10961, 260, 3800, .18, .6, .7), .02, 1.1), (grains(.7, 130, 10962, 260, 2400, (.004, .015)) * np.exp(-T(.7) / .2), .01, .6)), 1.7), 1.0, .2)


@sound('taijutsu.tentsui.hikkakeru', ja='踵が空に掛かる', en='A heel hooks the sky', dist=112)
def _(k):
    s = 2.6
    gl = [(koto(392 * 2 ** (n / 12), 1.4, 10970 + i), .16 + .045 * i, .22 + .02 * i) for i, n in enumerate((0, 1, 5, 7, 8, 12, 13, 17, 19, 20))]
    return reverb(mix(s, (bell(523, 2.2, 10980), .06, .35), (kinu(1.2, 10981, hata=5.5) * env(1.2, (0, 0), (.10, 1), (1.2, 0)), 0, .7), (thump(.5, 210, 90, .03, .10), .05, .8), *gl), 1.6, .32)


@sound('taijutsu.tentsui.otiru', ja='空を引きずって落ちる', en='Plunging with the sky in tow', dist=120)
def _(k):
    s = 1.7
    t = T(.9)
    fue = np.sin(2 * np.pi * np.cumsum(1350 - 880 * (t / .9) ** 1.4) / SR) * env(.9, (0, 0), (.08, 1), (.7, .8), (.9, 0))
    return reverb(drive(mix(s, (whoosh(1.0, 10990, 180, 3000, .72, .8, .7), 0, 1.2), (kinu(1.0, 10991, hata=17) * env(1.0, (0, 0), (.12, .8), (.8, 1), (1.0, 0)), 0, .8), (fue + .4 * bp(noise(.9, 10992), 900, 2600) * np.abs(fue), 0, .16), (rumble_(.9, 10993) * env(.9, (0, .2), (.9, 1)), .05, .6)), 1.5), 1.1, .2)


@sound('taijutsu.tentsui.tuku', ja='天ごと踏み落とす', en='The heel strikes, and the heavens with it', dist=144)
def _(k):
    s = 3.0
    return reverb(drive(mix(s, (thump(1.4, 160, 28, .03, .34), 0, 1.8), (thump(.4, 300, 80, .012, .06), 0, 1.0), (smack(.36, 11000, 150, 3600, .034), 0, 1.3), (rumble_(1.7, 11001), .02, 1.1), (grains(1.6, 170, 11002, 170, 2200, (.005, .024)) * np.exp(-T(1.6) / .42), .03, .9), (whoosh(1.0, 11003, 120, 1800, .08, .8, .6), .02, .9), (tsuzumi(1, 88), 0, .6)), 2.1), 1.6, .24)


@sound('taijutsu.tentsui.sora', ja='空が降ってかぶさる', en='The sky drapes over the field', dist=112)
def _(k):
    s = 3.0
    r = np.random.default_rng(11010)
    hosi = [(bell(float(f) * float(r.choice([1, 1, 2])), 1.2, 11011 + i), .34 + .09 * i + r.uniform(0, .04), .10 * (1 - i / 26)) for i, f in enumerate(r.choice([1047, 1175, 1397, 1568, 1760, 2093], 18))]
    return reverb(mix(s, (kinu(.8, 11050, 500, 3600, 7) * env(.8, (0, 0), (.13, 1), (.8, 0)), 0, 1.0), (thump(.7, 120, 46, .04, .16), .14, 1.2), (smack(.3, 11051, 160, 1600, .04), .14, .9), (whoosh(1.0, 11052, 140, 1300, .16, .8, .5), .02, .8), *hosi), 1.7, .32)


# ================================================================ 青行灯
def iki(s, seed, lo=500, hi=3600):
    """ふっ、と吹き消す息"""
    return bp(noise(s, seed), lo, hi) * env(s, (0, 0), (.012, 1), (.10, .5), (s, 0)) + .4 * bp(noise(s, seed + 1), 160, 500) * env(s, (0, 0), (.02, 1), (.14, 0), (s, 0))


@sound('doujutsu.aoandon.tomosu', ja='青い行灯が輪に灯る', en='Blue lanterns kindle in a ring', dist=48)
def _(k):
    s = 2.0
    po = [(mix(.3, (thump(.2, 300 + 14 * i, 170, .02, .05), 0, .5), (bp(noise(.22, 11100 + i), 400, 1900) * np.exp(-T(.22) / .05), 0, .5)), .02 + .055 * i, .7) for i in range(10)]
    return reverb(mix(s, *po, (bell(294, 1.9, 11120, 1.3), .02, .14), (bell(311, 1.7, 11121, 1.1), .30, .08), (lp(noise(1.8, 11122), 240) * env(1.8, (0, 0), (.6, 1), (1.8, 0)), 0, .5)), 1.6, .32)


@sound('doujutsu.aoandon.kieru', ja='灯が一つ「ふっ」と消える', en='One lantern is snuffed', dist=40, var=2)
def _(k):
    s = 1.6
    return reverb(mix(s, (iki(.34, 11130 + 7 * k), 0, 1.0), (bell(196 * (1 + .003 * k), 1.5, 11140 + k, 1.2), .10, .13), (lp(noise(1.2, 11142 + k), 200) * env(1.2, (0, 0), (.3, 1), (1.2, 0)), .05, .6)), 1.5, .30)


@sound('doujutsu.aoandon.katari', ja='低い語りの声', en='A low voice tells the tale', dist=40, var=5)
def _(k):
    s = .74
    r = np.random.default_rng(11150 + k)
    form = {'a': ((640, 1), (1120, .6), (2500, .25)), 'o': ((430, 1), (820, .6), (2400, .2)), 'u': ((330, 1), (1050, .35), (2300, .2)), 'i': ((300, 1), (2050, .4), (2900, .25)), 'e': ((460, 1), (1750, .45), (2600, .25))}
    # 言葉にはならない、抑揚だけの語り
    bo = [['u', 'a', 'i', 'o'], ['a', 'o', 'e', 'u'], ['o', 'u', 'a', 'a'], ['i', 'e', 'o', 'u'], ['e', 'a', 'u', 'o']][k]
    o, t = [], .02
    for i, b in enumerate(bo):
        L = r.uniform(.12, .17)
        f = 104 * (1 - .05 * i) * r.uniform(.96, 1.05)
        o.append((voice(L + .05, np.linspace(f * 1.04, f * .95, len(T(L + .05))), form[b], 11160 + 10 * k + i, .30, .30) * env(L + .05, (0, 0), (.03, 1), (L, .7), (L + .05, 0)), t, .8))
        t += L
    return reverb(lp(mix(s, *o), 2600), 1.2, .34)


@sound('doujutsu.aoandon.kuru', ja='闇の底から、それが来る', en='It rises from the dark', dist=88)
def _(k):
    s = 3.2
    t = T(1.7)
    f = 74 + 42 * np.clip(t / 1.7, 0, 1) ** 2 + 1.6 * np.sin(2 * np.pi * 4.6 * t)
    koe = voice(1.7, f * 2, ((520, 1), (930, .7), (2700, .3)), 11201, .5, .35) * env(1.7, (0, 0), (.7, .5), (1.35, 1), (1.7, 0))
    kisi = np.sign(np.sin(2 * np.pi * np.cumsum(19 + 34 * (t / 1.7) ** 2) / SR)) * bp(noise(1.7, 11202), 500, 2300) * env(1.7, (0, 0), (.3, .5), (1.2, 1), (1.7, 0))
    return reverb(drive(mix(s, (lp(noise(1.9, 11203), 150) * env(1.9, (0, 0), (1.2, 1), (1.9, 0)), 0, 2.0), (rumble_(1.8, 11204) * env(1.8, (0, 0), (.9, 1), (1.8, .2)), 0, .7), (koe, .05, .55), (kisi, .10, .22), (kinu(1.3, 11205, 400, 2400, 5) * env(1.3, (0, 0), (.7, 1), (1.3, 0)), .35, .4), (bell(98, 2.6, 11206, 2.0), .62, .5), (bell(103.8, 2.4, 11207, 1.8), .64, .35)), 1.4), 1.8, .32)


@sound('doujutsu.aoandon.tojiru', ja='口と両手が閉じる', en='Jaws and hands close', dist=104)
def _(k):
    s = 2.6
    return reverb(drive(mix(s, (thump(.9, 150, 32, .025, .18), 0, 1.6), (wood(.3, 170, 11220, .06), 0, 1.1), (wood(.3, 232, 11221, .05), .012, .8), (smack(.24, 11222, 200, 2600, .026), 0, 1.1), (whoosh(.9, 11223, 130, 1500, .10, .8, .5), .02, .9), (iki(.5, 11224, 300, 2400), .34, .7), (bell(147, 2.0, 11225, 1.5), .36, .22)), 1.7), 1.6, .28)


# ================================================================ 四方結界
def asaha(s, n, seed, lo=2200, hi=7600, t0=.0, haba=.5):
    """薄い硬い葉が触れ合う音を n 枚"""
    r = np.random.default_rng(seed)
    o = []
    for i in range(n):
        f = np.exp(r.uniform(np.log(lo), np.log(hi)))
        L = r.uniform(.05, .16)
        t = T(L)
        o.append((np.sin(2 * np.pi * f * t) * np.exp(-t / (L * .28)) + .5 * np.sin(2 * np.pi * f * 1.51 * t) * np.exp(-t / (L * .16)), t0 + haba * r.beta(1.4, 2.6), r.uniform(.15, .6)))
    return mix(s, *o)


@sound('fuuin.shihou_kekkai.kasiwade', ja='柏手がひとつ', en='One ritual clap', dist=48)
def _(k):
    return reverb(mix(1.6, (smack(.10, 11301, 700, 5200, .010), 0, 1.3), (smack(.16, 11302, 260, 1600, .024), .001, 1.0), (thump(.14, 330, 170, .012, .03), 0, .5), (bell(587, 1.3, 11303, .8), .02, .10)), 1.9, .34)


@sound('fuuin.shihou_kekkai.hasira', ja='柱が地を割って立つ', en='A pillar bursts from the ground', dist=80)
def _(k):
    s = 1.9
    return reverb(drive(mix(s, (thump(.8, 118, 36, .03, .16), 0, 1.6), (rumble_(.7, 11310) * env(.7, (0, 0), (.02, 1), (.7, 0)), 0, .9), (wood(.4, 148, 11311, .10), .055, 1.0), (wood(.3, 222, 11312, .07), .062, .5), (whoosh(.26, 11313, 220, 1900, .10, .8, .6), 0, .8), (grains(.7, 90, 11314, 300, 2200, (.004, .02)) * env(.7, (0, .4), (.06, 1), (.7, 0)), .05, .55), (bell(440, 1.6, 11315, 1.0), .16, .12)), 1.5), 1.4, .24)


@sound('fuuin.shihou_kekkai.nawa', ja='注連縄が柱から柱へ走る', en='The sacred rope runs from post to post', dist=56)
def _(k):
    s = 1.5
    po = []
    for i in range(4):
        t = .15 * i
        po += [(whoosh(.22, 11320 + i, 240, 1700 + 240 * i, .09, .7, .7), t, .8), (grains(.18, 160, 11330 + i, 500, 2600, (.002, .01)) * env(.18, (0, 0), (.05, 1), (.18, 0)), t + .03, .5), (thump(.16, 210 + 18 * i, 120, .012, .035), t + .19, .75), (kinu(.24, 11340 + i, 900, 5200, 30) * env(.24, (0, 0), (.06, 1), (.24, 0)), t + .05, .35)]
    return reverb(mix(s, *po), .9, .20)


@sound('fuuin.shihou_kekkai.kabe', ja='縄が張りつめ、麻の葉の壁が降りる', en='The rope snaps taut and the walls descend', dist=96)
def _(k):
    s = 3.2
    kos = [(koto(f, 1.6, 11350 + i) * .8, .04 + .045 * i, .42) for i, f in enumerate((220, 293.7, 329.6, 440, 587.3, 659.3, 880))]
    return reverb(mix(s, (drive(thump(.7, 170, 52, .02, .12), 1.6), 0, 1.3), (wood(.24, 330, 11351, .04), 0, .8), (bell(392, 2.8, 11352, 2.0), .02, .60), (bell(784, 2.2, 11353, 1.4), .025, .26), (kinu(.75, 11354, 700, 6200, 14) * env(.75, (0, 0), (.10, 1), (.75, 0)), .02, .75), (asaha(1.2, 54, 11355, 1900, 6400, .05, .6), 0, .45), *kos, (thump(.5, 90, 40, .03, .12), .35, .8)), 1.9, .32)


@sound('fuuin.shihou_kekkai.ateru', ja='結界が攻めを受け止める', en='The barrier takes a blow', dist=48, var=3)
def _(k):
    s = 1.5
    f = (494, 554, 440)[k]
    return reverb(mix(s, (thump(.3, 240, 96, .014, .05), 0, 1.0), (wood(.2, 420 + 40 * k, 11360 + k, .035), 0, .7), (bell(f, 1.3, 11364 + k, .8), .004, .42), (bell(f * 1.5, 1.0, 11367 + k, .5), .03, .20), (asaha(.7, 18, 11370 + k, 2400, 7000, .01, .35), 0, .45), (whoosh(.4, 11374 + k, 500, 2600, .06, .6, .6), .02, .35)), 1.3, .26)


@sound('fuuin.shihou_kekkai.hiraku', ja='麻の葉がいっせいに散る', en='The hemp leaves scatter outward', dist=112)
def _(k):
    s = 3.2
    return reverb(drive(mix(s, (bell(392, 3.0, 11380, 2.2), 0, .55), (bell(196, 3.0, 11381, 2.4), 0, .5), (kinu(.24, 11382, 500, 3000, 20) * env(.24, (0, 0), (.20, 1), (.24, 0)), 0, .5), (thump(.8, 150, 38, .03, .17), .19, 1.5), (whoosh(1.1, 11383, 180, 3600, .16, .9, .8), .19, 1.1), (asaha(1.8, 130, 11384, 1700, 7200, .02, 1.2), .19, .75), (whoosh(.9, 11385, 700, 5200, .20, .4, 1), .30, .5), (thump(.4, 130, 60, .02, .07), .72, .5), (rumble_(.8, 11386) * env(.8, (0, 0), (.3, 1), (.8, 0)), .60, .5)), 1.3), 1.8, .28)


@sound('fuuin.shihou_kekkai.kowareru', ja='結界が砕ける', en='The barrier shatters', dist=96)
def _(k):
    s = 2.4
    return reverb(drive(mix(s, (smack(.2, 11390, 500, 5200, .02), 0, 1.2), (thump(.6, 190, 48, .02, .11), 0, 1.3), (wood(.3, 260, 11391, .05), .01, .8), (wood(.3, 196, 11392, .06), .09, .7), (asaha(1.4, 95, 11393, 1500, 6200, .0, .8), .01, .9), (bell(370, 1.6, 11394, .9), 0, .34), (bell(392.5, 1.5, 11395, .8), .01, .30), (kinu(.6, 11396, 400, 3200, 12) * env(.6, (0, 0), (.08, 1), (.6, 0)), .10, .5)), 1.6), 1.4, .24)


# ================================================================ 折鶴の舞
def pata(L, seed, f=1500, w=.012):
    """紙を一度、ぱた、と折る。腰のある紙の乾いた音"""
    return bp(noise(L, seed), f * .55, f * 3.2) * env(L, (0, 0), (.002, 1), (w, .35), (L, 0)) + .45 * bp(noise(L, seed + 1), 180, 620) * np.exp(-T(L) / .010)


@sound('ninpo.orizuru.maku', ja='千代紙を宙へ撒く', en='Patterned paper is flung skyward', dist=40)
def _(k):
    s = 1.6
    r = np.random.default_rng(11401)
    hira = [(pata(.09, 11410 + 3 * i, r.uniform(900, 2600), r.uniform(.01, .03)), .22 + 1.0 * r.beta(1.2, 2.4), r.uniform(.12, .38)) for i in range(46)]
    return reverb(mix(s, (kinu(.20, 11402, 700, 4200, 24) * env(.20, (0, 0), (.14, .8), (.20, 0)), 0, .5), (whoosh(.5, 11403, 260, 3400, .10, .7, .9), .17, .95), (smack(.10, 11404, 900, 6000, .014), .19, .7), *hira), .9, .20)


@sound('ninpo.orizuru.oru', ja='紙がぱたぱたと折られて鶴になる', en='Sheets fold themselves into cranes', dist=40)
def _(k):
    s = 2.2
    r = np.random.default_rng(11450)
    o = []
    for i in range(24):
        t0 = .02 + .62 * r.random()
        f = r.uniform(1100, 2300)
        for j in range(4):
            o.append((pata(.05, 11500 + 11 * i + j, f * (1 + .10 * j), .009), t0 + .13 * j, .34 + .06 * j))
        o.append((bp(noise(.16, 11800 + i), 300, 1900) * env(.16, (0, 0), (.03, 1), (.16, 0)), t0 + .54, .30))
    ha = [(bp(noise(.10, 11850 + i), 260, 1500) * env(.10, (0, 0), (.03, 1), (.10, 0)), .85 + .105 * i, .34 + .05 * (i % 2)) for i in range(10)]
    return reverb(mix(s, *o, *ha, (koto(880, 1.0, 11460), .62, .16), (koto(1174.7, 1.0, 11461), .72, .14)), 1.0, .22)


@sound('ninpo.orizuru.humu', ja='鶴を踏んで跳ぶ', en='A leap off paper wings', dist=32)
def _(k):
    s = 1.0
    return reverb(mix(s, *[(pata(.07, 11470 + 2 * i, 1200 + 160 * i, .012), .012 * i, .5) for i in range(5)], (thump(.2, 260, 130, .015, .035), 0, .8), (whoosh(.45, 11480, 300, 2900, .09, .7, .8), .03, .8)), .8, .18)


@sound('ninpo.orizuru.tobu', ja='折鶴の群れが飛び立つ', en='A flight of cranes darts away', dist=48, var=2)
def _(k):
    s = 1.3
    ha = [(bp(noise(.075, 11900 + 20 * k + i), 380, 2300) * env(.075, (0, 0), (.02, 1), (.075, 0)), .02 + .040 * i, .62 * (1 - .05 * i)) for i in range(12)]
    return reverb(mix(s, *ha, (whoosh(.6, 11940 + k, 500, 4200, .18, .5, .9), .04, .75), (koto(1318.5 if k else 987.8, .9, 11945 + k), .02, .16)), 1.0, .22)


@sound('ninpo.orizuru.kiru', ja='紙の刃が切り抜ける', en='A paper edge slices past', dist=40, var=3)
def _(k):
    s = .8
    return reverb(mix(s, (bp(noise(.13, 11960 + k), 2200, 9000) * env(.13, (0, 0), (.012, 1), (.05, .3), (.13, 0)), 0, 1.0), (whoosh(.22, 11964 + k, 900, 6200, .05, .4, .8), 0, .8), (pata(.06, 11968 + k, 1900, .010), .012, .6), (thump(.10, 230, 150, .010, .02), .004, .4)), .7, .16)


@sound('ninpo.orizuru.yabureru', ja='鶴が身代わりに破れる', en='A crane tears in your stead', dist=36, var=2)
def _(k):
    s = .9
    t = T(.24)
    saku = bp(noise(.24, 11980 + k), 900, 6500) * (np.sin(2 * np.pi * np.cumsum(70 + 160 * t / .24) / SR) > -.2) * env(.24, (0, 0), (.01, 1), (.24, 0))
    return reverb(mix(s, (saku, 0, .95), (thump(.14, 210, 120, .012, .03), 0, .7), (pata(.08, 11984 + k, 1400, .015), .15, .4), (pata(.08, 11988 + k, 1100, .02), .30, .25)), .8, .18)


# ================================================================ 言霊・止
def fude_oto(s, seed, lo=260, hi=1900):
    """濡れた大筆が紙をこする"""
    t = T(s)
    return bp(noise(s, seed), lo, hi) * (.55 + .45 * np.abs(np.sin(2 * np.pi * np.cumsum(16 + 26 * t / s) / SR))) * env(s, (0, 0), (.04, 1), (s * .7, .55), (s, 0)) + .5 * bp(noise(s, seed + 1), 90, 260) * env(s, (0, 0), (.03, 1), (s, 0))


@sound('fuuin.kotodama_shi.kaku', ja='大筆が一画を引き、太鼓が鳴る', en='A stroke is brushed to a drumbeat', dist=88)
def _(k):
    s = 2.0
    return reverb(drive(mix(s, (thump(1.1, 128, 58, .03, .22), 0, 1.5), (wood(.18, 210, 12001, .03), 0, .45), (smack(.12, 12002, 200, 1800, .018), 0, .7), (fude_oto(.34, 12003), .0, .85), (grains(.4, 60, 12004, 700, 3200, (.004, .02)) * env(.4, (0, 0), (.1, 1), (.4, 0)), .16, .30)), 1.35), 1.7, .30)


@sound('fuuin.kotodama_shi.naga', ja='最後の長い一画', en='The long final stroke', dist=96)
def _(k):
    s = 2.6
    return reverb(drive(mix(s, (thump(1.5, 104, 42, .04, .34), 0, 1.7), (wood(.2, 170, 12011, .035), 0, .45), (smack(.14, 12012, 160, 1500, .02), 0, .7), (fude_oto(.62, 12013, 220, 2300), .0, 1.0), (thump(.7, 118, 60, .03, .14), .20, .55), (grains(.6, 70, 12014, 600, 3000, (.004, .02)) * env(.6, (0, 0), (.25, 1), (.6, 0)), .30, .30)), 1.35), 1.9, .32)


@sound('fuuin.kotodama_shi.osu', ja='朱の印が押され、すべてが止まる', en='The seal lands and all is still', dist=128)
def _(k):
    s = 4.6
    # 「どん」のあと、音まで縫い止められて、耳鳴りのような澄んだ音だけが細く残る
    t = T(4.4)
    hoso = (np.sin(2 * np.pi * 1174.7 * t) + .5 * np.sin(2 * np.pi * 1177.3 * t) + .22 * np.sin(2 * np.pi * 2349.4 * t)) * env(4.4, (0, 0), (.25, .7), (1.6, .5), (4.4, 0))
    don = mix(1.5, (thump(1.4, 122, 30, .05, .30), 0, 1.9), (smack(.2, 12021, 160, 2600, .022), 0, 1.0), (wood(.3, 140, 12022, .06), 0, .9), (voice(.42, np.linspace(150, 118, len(T(.42))), ((560, 1), (980, .6), (2400, .3)), 12023, .45, .25) * env(.42, (0, 0), (.02, 1), (.42, 0)), .0, .55), (rumble_(.9, 12024), 0, .7))
    don = reverb(drive(don, 1.6), 1.2, .22)
    don = don[:int(1.15 * SR)] * env(1.15, (0, 1), (.62, 1), (.70, 0), (1.15, 0))[:len(don[:int(1.15 * SR)])]
    return mix(s, (don, 0, 1.0), (hoso, .18, .055), (bell(587, 4.0, 12025, 3.2), .02, .16))


@sound('fuuin.kotodama_shi.toku', ja='字が流れ落ち、世界が動き出す', en='The word runs down and the world moves again', dist=104)
def _(k):
    s = 3.0
    sz = [(bp(noise(.05, 12100 + i), 500 + 40 * i, 2600) * np.exp(-T(.05) / .010) + .7 * np.sin(2 * np.pi * (520 + 23 * (i % 9)) * T(.05) * (1 + 2.4 * T(.05))) * np.exp(-T(.05) / .012), .30 + 1.1 * np.random.default_rng(12200 + i).beta(1.3, 2.2), .30) for i in range(34)]
    return reverb(drive(mix(s, (whoosh(.7, 12031, 160, 2200, .30, .8, .7), 0, .9), (bp(noise(1.1, 12032), 120, 900) * env(1.1, (0, 0), (.22, 1), (1.1, 0)), .08, .9), (thump(.9, 130, 40, .03, .18), .06, 1.2), (smack(.22, 12033, 220, 2400, .03), .06, .8), *sz), 1.3), 1.3, .26)


# ================================================================ 百裂掌
@sound('taijutsu.hyakuretsushou.iki', ja='短く息を吸い、気を込める', en='A short, gathered breath', dist=24)
def _(k):
    s = .9
    return reverb(mix(s, (bp(noise(.34, 12301), 700, 3600) * env(.34, (0, 0), (.24, 1), (.30, .7), (.34, 0)), 0, .55), (voice(.28, np.linspace(165, 128, len(T(.28))), ((620, 1), (1080, .6), (2500, .25)), 12302, .35, .35) * env(.28, (0, 0), (.02, 1), (.28, 0)), .33, .75), (thump(.25, 120, 70, .02, .06), .33, .7)), .7, .16)


@sound('taijutsu.hyakuretsushou.utu', ja='掌が次々に打ち込まれる', en='Palms land in a barrage', dist=32, var=6)
def _(k):
    s = .42
    r = np.random.default_rng(12310 + k)
    f = r.uniform(.88, 1.14)
    return reverb(drive(mix(s, (smack(.09, 12320 + k, 500 * f, 4200 * f, .010), .012, 1.1), (thump(.14, 190 * f, 92 * f, .010, .028), .012, 1.0), (whoosh(.09, 12330 + k, 500, 3200, .03, .6, .7), 0, .45), (bp(noise(.07, 12340 + k), 260 * f, 900) * np.exp(-T(.07) / .014), .012, .7)), 1.3), .45, .12)


@sound('taijutsu.hyakuretsushou.sime', ja='両の掌が重く抜ける', en='Twin palms drive clean through', dist=72)
def _(k):
    s = 2.4
    r = np.random.default_rng(12350)
    ato = [(smack(.08, 12360 + i, 500, 3600, .009), .05 + .32 * r.random() ** 1.4, r.uniform(.12, .34)) for i in range(20)]
    return reverb(drive(mix(s, (thump(1.2, 142, 34, .035, .22), 0, 1.9), (smack(.20, 12351, 260, 4200, .020), 0, 1.3), (smack(.20, 12352, 200, 2600, .026), .014, 1.0), (wood(.22, 180, 12353, .04), 0, .6), (whoosh(.9, 12354, 140, 2600, .07, .9, .7), .03, 1.1), *ato, (rumble_(.8, 12355), .02, .55), (voice(.36, np.linspace(178, 120, len(T(.36))), ((700, 1), (1150, .65), (2500, .3)), 12356, .4, .25) * env(.36, (0, 0), (.02, 1), (.36, 0)), 0, .6)), 1.55), 1.1, .22)
