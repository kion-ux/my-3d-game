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
